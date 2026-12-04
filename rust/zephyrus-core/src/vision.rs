use crate::delta::DeltaVisionTracker;
use crate::elixir::{BattlePhase, ElixirEstimator};
use crate::game_state::{GameStateSnapshot, HandSlotState};
use crate::knowledge::{normalize_card_key, KnowledgeBase};
use crate::spatial::{compute_calibrated_rois, PixelRect, ScreenGeometry};
use serde::{Deserialize, Serialize};
use std::collections::HashMap;
use std::ffi::CString;

const INPUT_SIZE: usize = 224;
const NUM_CHANNELS: usize = 3;
const TARGET_BRIGHTNESS: f32 = 0.45;
const MIN_CLASS_CONFIDENCE: f32 = 0.25;
const SLOT_GRACE_MISSES: u8 = 5;

#[cfg(target_os = "android")]
extern "C" {
    fn zephyrus_ort_init(model_path: *const std::os::raw::c_char) -> i32;
    fn zephyrus_ort_classify(chw_rgb_224: *const f32, out_probs: *mut f32, max_classes: i32) -> i32;
    fn zephyrus_ort_release();
}

#[cfg(not(target_os = "android"))]
unsafe fn zephyrus_ort_init(_model_path: *const std::os::raw::c_char) -> i32 {
    0
}

#[cfg(not(target_os = "android"))]
unsafe fn zephyrus_ort_classify(_chw: *const f32, _out_probs: *mut f32, _max_classes: i32) -> i32 {
    -1
}

#[cfg(not(target_os = "android"))]
unsafe fn zephyrus_ort_release() {}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct VisionUpdateResult {
    pub snapshot: GameStateSnapshot,
    pub slots_classified: usize,
    pub vision_latency_ms: u64,
}

pub struct VisionPipeline {
    ort_ready: bool,
    idx_to_key: HashMap<usize, String>,
    delta: DeltaVisionTracker,
    elixir: ElixirEstimator,
    state: GameStateSnapshot,
    slot_miss_counts: [u8; 5],
    non_battle_frames: u8,
    chw_buffer: Vec<f32>,
    probs_buffer: Vec<f32>,
}

impl Default for VisionPipeline {
    fn default() -> Self {
        Self::new()
    }
}

impl VisionPipeline {
    pub fn new() -> Self {
        Self {
            ort_ready: false,
            idx_to_key: HashMap::new(),
            delta: DeltaVisionTracker::default(),
            elixir: ElixirEstimator::new(),
            state: GameStateSnapshot::default(),
            slot_miss_counts: [0; 5],
            non_battle_frames: 0,
            chw_buffer: vec![0.0f32; NUM_CHANNELS * INPUT_SIZE * INPUT_SIZE],
            probs_buffer: vec![0.0f32; 256],
        }
    }

    pub fn init_classifier(&mut self, model_path: &str, classes_json: &str) -> Result<usize, String> {
        let raw_map: HashMap<String, String> =
            serde_json::from_str(classes_json).map_err(|e| format!("Invalid card_classes.json: {e}"))?;
        let mut parsed = HashMap::with_capacity(raw_map.len());
        for (k, v) in raw_map {
            if let Ok(idx) = k.parse::<usize>() {
                parsed.insert(idx, v);
            }
        }
        self.idx_to_key = parsed;

        let c_path = CString::new(model_path).map_err(|_| "Invalid model path".to_string())?;
        // SAFETY: CString owns a NUL-terminated path for the full synchronous C call.
        // Android production calls are serialized by the JNI engine mutex.
        let rc = unsafe { zephyrus_ort_init(c_path.as_ptr()) };
        if rc != 0 {
            self.ort_ready = false;
            return Err(format!("ONNX Runtime vision init failed with code {rc}"));
        }
        self.ort_ready = true;
        Ok(self.idx_to_key.len())
    }

    pub fn is_ready(&self) -> bool {
        self.ort_ready && !self.idx_to_key.is_empty()
    }

    pub fn supported_keys(&self) -> Vec<String> {
        self.idx_to_key.values().cloned().collect()
    }

    pub fn current_state(&self) -> &GameStateSnapshot {
        &self.state
    }

    pub fn set_last_played(&mut self, card: String, cost: u8) {
        self.state.last_played_card = Some(card);
        self.state.last_played_cost = Some(cost);
    }

    #[expect(clippy::too_many_arguments, reason = "Simulator state injection mirrors VisionPipeline snapshot fields directly")]
    pub fn apply_simulator_state(
        &mut self,
        session_id: u64,
        hand_cards: [Option<String>; 4],
        next_card: Option<String>,
        elixir_value: f32,
        phase: BattlePhase,
        now_ms: u64,
        kb: &KnowledgeBase,
    ) -> GameStateSnapshot {
        let el = self.elixir.set_simulator_elixir(elixir_value, phase, now_ms);
        let mut hand: [Option<HandSlotState>; 4] = [None, None, None, None];
        for (idx, maybe_name) in hand_cards.into_iter().enumerate() {
            if let Some(name) = maybe_name {
                let cost = kb.effective_elixir_cost(&name, self.state.last_played_cost);
                let affordable = cost.map(|c| c <= el.integer_value);
                hand[idx] = Some(HandSlotState {
                    slot_index: idx,
                    card_name: name,
                    confidence: 1.0,
                    observed_at_ms: now_ms,
                    affordable,
                });
            }
        }
        let next = next_card.map(|name| HandSlotState {
            slot_index: 4,
            card_name: name,
            confidence: 1.0,
            observed_at_ms: now_ms,
            affordable: None,
        });
        self.state = GameStateSnapshot {
            session_id,
            updated_at_ms: now_ms,
            in_battle: true,
            battle_phase: Some(phase),
            hand,
            next_card: next,
            elixir: el,
            last_played_card: self.state.last_played_card.clone(),
            last_played_cost: self.state.last_played_cost,
            frame_freshness_ms: 0,
            observation_valid: true,
        };
        self.state.clone()
    }

    pub fn reset_for_session(&mut self, session_id: u64) {
        self.delta.reset();
        self.elixir.reset();
        self.slot_miss_counts = [0; 5];
        self.non_battle_frames = 0;
        self.state = GameStateSnapshot {
            session_id,
            ..Default::default()
        };
    }

    #[expect(clippy::too_many_arguments, reason = "Hot-path frame processor taking borrowed slice and geometry by value")]
    pub fn process_frame(
        &mut self,
        session_id: u64,
        argb_pixels: &[u32],
        geom: ScreenGeometry,
        deck_cards: &[String],
        phase: BattlePhase,
        now_ms: u64,
        kb: &KnowledgeBase,
    ) -> VisionUpdateResult {
        let t0 = std::time::Instant::now();
        if !geom.is_supported() || argb_pixels.len() < (geom.width as usize * geom.height as usize) {
            return VisionUpdateResult {
                snapshot: self.state.clone(),
                slots_classified: 0,
                vision_latency_ms: t0.elapsed().as_millis() as u64,
            };
        }

        let rois = compute_calibrated_rois(geom);
        let slot_rois: [PixelRect; 5] = [
            rois.card_slots[0],
            rois.card_slots[1],
            rois.card_slots[2],
            rois.card_slots[3],
            rois.next_card,
        ];

        let decision = self.delta.evaluate_frame(
            argb_pixels,
            geom.width,
            geom.height,
            &slot_rois,
            now_ms,
            400,
        );

        if !decision.in_battle_visual {
            self.non_battle_frames = self.non_battle_frames.saturating_add(1);
            if self.non_battle_frames >= 8 {
                self.state.in_battle = false;
                self.state.observation_valid = false;
                self.state.hand = [None, None, None, None];
                self.state.next_card = None;
                self.elixir.reset();
            }
            self.state.session_id = session_id;
            self.state.updated_at_ms = now_ms;
            return VisionUpdateResult {
                snapshot: self.state.clone(),
                slots_classified: 0,
                vision_latency_ms: t0.elapsed().as_millis() as u64,
            };
        }

        self.non_battle_frames = 0;
        let elixir_est = self.elixir.observe_from_frame(
            argb_pixels,
            geom.width,
            geom.height,
            rois.elixir_bar,
            phase,
            now_ms,
        );

        // Map deck cards to classifier indices
        let deck_indices = self.map_deck_indices(deck_cards, kb);
        let mut classified_count = 0usize;

        if self.ort_ready && !deck_indices.is_empty() {
            for &slot_idx in &decision.slots_to_classify {
                let roi = slot_rois[slot_idx];
                self.fill_chw_from_roi(argb_pixels, geom.width, geom.height, roi);
                // SAFETY: the input buffer contains 3*224*224 floats and both buffers
                // outlive this synchronous call; C caps writes at probs_buffer.len().
                let out_len = unsafe {
                    zephyrus_ort_classify(
                        self.chw_buffer.as_ptr(),
                        self.probs_buffer.as_mut_ptr(),
                        self.probs_buffer.len() as i32,
                    )
                };
                if out_len > 0 {
                    classified_count += 1;
                    let mut best_name: Option<String> = None;
                    let mut best_prob = 0.0f32;
                    for &(cls_idx, ref card_name) in &deck_indices {
                        if cls_idx < out_len as usize {
                            let p = self.probs_buffer[cls_idx];
                            if p > best_prob {
                                best_prob = p;
                                best_name = Some(card_name.clone());
                            }
                        }
                    }
                    if let Some(name) = best_name.filter(|_| best_prob >= MIN_CLASS_CONFIDENCE) {
                        self.slot_miss_counts[slot_idx] = 0;
                        let slot_state = HandSlotState {
                            slot_index: slot_idx,
                            card_name: name,
                            confidence: best_prob,
                            observed_at_ms: now_ms,
                            affordable: None,
                        };
                        if slot_idx < 4 {
                            self.state.hand[slot_idx] = Some(slot_state);
                        } else {
                            self.state.next_card = Some(slot_state);
                        }
                    } else {
                        self.slot_miss_counts[slot_idx] = self.slot_miss_counts[slot_idx].saturating_add(1);
                        if self.slot_miss_counts[slot_idx] > SLOT_GRACE_MISSES {
                            if slot_idx < 4 {
                                self.state.hand[slot_idx] = None;
                            } else {
                                self.state.next_card = None;
                            }
                        }
                    }
                }
            }
        }

        // Update affordability flags from live elixir
        let avail = if elixir_est.confidence >= 0.60 {
            Some(elixir_est.integer_value)
        } else {
            None
        };
        for slot in self.state.hand.iter_mut().flatten() {
            slot.affordable = avail.and_then(|a| {
                kb.effective_elixir_cost(&slot.card_name, self.state.last_played_cost)
                    .map(|c| c <= a)
            });
        }

        self.state.session_id = session_id;
        self.state.updated_at_ms = now_ms;
        self.state.in_battle = true;
        self.state.battle_phase = Some(phase);
        self.state.elixir = elixir_est;
        self.state.frame_freshness_ms = 0;
        self.state.observation_valid = true;

        VisionUpdateResult {
            snapshot: self.state.clone(),
            slots_classified: classified_count,
            vision_latency_ms: t0.elapsed().as_millis() as u64,
        }
    }

    fn map_deck_indices(&self, deck_cards: &[String], kb: &KnowledgeBase) -> Vec<(usize, String)> {
        let mut out = Vec::new();
        for card_name in deck_cards {
            let want_norm = normalize_card_key(card_name);
            let meta_key_norm = kb
                .get_card(card_name)
                .map(|m| normalize_card_key(&m.key))
                .unwrap_or_else(|| want_norm.clone());
            for (&idx, cls_key) in &self.idx_to_key {
                let cls_norm = normalize_card_key(cls_key);
                if cls_norm == want_norm || cls_norm == meta_key_norm {
                    out.push((idx, card_name.clone()));
                    break;
                }
            }
        }
        out
    }

    fn fill_chw_from_roi(&mut self, pixels: &[u32], fw: u32, fh: u32, roi: PixelRect) {
        let x0 = roi.x.min(fw.saturating_sub(1)) as f32;
        let y0 = roi.y.min(fh.saturating_sub(1)) as f32;
        let rw = roi.w.min(fw.saturating_sub(roi.x)).max(1) as f32;
        let rh = roi.h.min(fh.saturating_sub(roi.y)).max(1) as f32;

        let plane = INPUT_SIZE * INPUT_SIZE;
        let mut bright_sum = 0.0f32;

        for dy in 0..INPUT_SIZE {
            let sy = (y0 + ((dy as f32 + 0.5) / INPUT_SIZE as f32) * rh)
                .clamp(0.0, (fh - 1) as f32) as usize;
            let row_off = sy * fw as usize;
            let out_row = dy * INPUT_SIZE;
            for dx in 0..INPUT_SIZE {
                let sx = (x0 + ((dx as f32 + 0.5) / INPUT_SIZE as f32) * rw)
                    .clamp(0.0, (fw - 1) as f32) as usize;
                let px = pixels[row_off + sx];
                let r = ((px >> 16) & 0xFF) as f32 / 255.0;
                let g = ((px >> 8) & 0xFF) as f32 / 255.0;
                let b = (px & 0xFF) as f32 / 255.0;
                let idx = out_row + dx;
                self.chw_buffer[idx] = r;
                self.chw_buffer[plane + idx] = g;
                self.chw_buffer[2 * plane + idx] = b;
                bright_sum += (r + g + b) / 3.0;
            }
        }

        // Normalize brightness for dimmed cards (insufficient elixir)
        let mean = bright_sum / plane as f32;
        if mean > 0.01 {
            let scale = TARGET_BRIGHTNESS / mean;
            if !(0.9..=1.1).contains(&scale) {
                for v in &mut self.chw_buffer {
                    *v = (*v * scale).clamp(0.0, 1.0);
                }
            }
        }
    }
}

impl Drop for VisionPipeline {
    fn drop(&mut self) {
        if self.ort_ready {
            // SAFETY: production engine ownership serializes C runtime release with use.
            unsafe { zephyrus_ort_release() };
        }
    }
}
