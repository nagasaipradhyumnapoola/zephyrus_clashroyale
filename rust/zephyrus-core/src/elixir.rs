use crate::spatial::PixelRect;
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum BattlePhase {
    Normal1x,
    Double2x,
    Triple3x,
    Unknown,
}

impl BattlePhase {
    pub fn regen_per_second(&self) -> f32 {
        match self {
            BattlePhase::Normal1x => 1.0 / 2.8,
            BattlePhase::Double2x => 1.0 / 1.4,
            BattlePhase::Triple3x => 1.0 / 0.933,
            BattlePhase::Unknown => 1.0 / 2.8,
        }
    }
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum ObservationStatus {
    Valid,
    Uncertain,
    Unavailable,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ElixirEstimate {
    pub value: f32,
    pub integer_value: u8,
    pub confidence: f32,
    pub timestamp_ms: u64,
    pub phase: BattlePhase,
    pub status: ObservationStatus,
}

impl Default for ElixirEstimate {
    fn default() -> Self {
        Self {
            value: 0.0,
            integer_value: 0,
            confidence: 0.0,
            timestamp_ms: 0,
            phase: BattlePhase::Unknown,
            status: ObservationStatus::Unavailable,
        }
    }
}

/// Estimates live available elixir (0..=10) from the calibrated Clash Royale elixir bar
/// using magenta/violet pip color classification + temporal smoothing.
pub struct ElixirEstimator {
    last_estimate: ElixirEstimate,
    consecutive_uncertain: u32,
}

impl Default for ElixirEstimator {
    fn default() -> Self {
        Self::new()
    }
}

impl ElixirEstimator {
    pub fn new() -> Self {
        Self {
            last_estimate: ElixirEstimate::default(),
            consecutive_uncertain: 0,
        }
    }

    pub fn current(&self) -> ElixirEstimate {
        self.last_estimate.clone()
    }

    pub fn reset(&mut self) {
        self.last_estimate = ElixirEstimate::default();
        self.consecutive_uncertain = 0;
    }

    /// Analyze the elixir bar strip inside a full ARGB frame and update temporal state.
    pub fn observe_from_frame(
        &mut self,
        argb_pixels: &[u32],
        frame_w: u32,
        frame_h: u32,
        roi: PixelRect,
        phase: BattlePhase,
        now_ms: u64,
    ) -> ElixirEstimate {
        if frame_w == 0 || frame_h == 0 || roi.w < 20 || roi.h < 4 {
            return self.mark_uncertain(now_ms, phase);
        }
        let x0 = roi.x.min(frame_w.saturating_sub(1));
        let y0 = roi.y.min(frame_h.saturating_sub(1));
        let x1 = (roi.x + roi.w).min(frame_w);
        let y1 = (roi.y + roi.h).min(frame_h);
        if x1 <= x0 || y1 <= y0 || argb_pixels.len() < (frame_w as usize * frame_h as usize) {
            return self.mark_uncertain(now_ms, phase);
        }

        let bar_w = (x1 - x0) as usize;
        let bar_h = (y1 - y0) as usize;
        let mut pip_ratios = [0.0f32; 10];
        let mut white_flash_pixels = 0usize;
        let mut total_sampled = 0usize;

        for (pip, ratio_slot) in pip_ratios.iter_mut().enumerate() {
            let px_start = x0 as usize + (pip * bar_w) / 10;
            let px_end = x0 as usize + ((pip + 1) * bar_w) / 10;
            let mut magenta_hits = 0usize;
            let mut dark_hits = 0usize;
            let mut samples = 0usize;

            for y in (y0 as usize + bar_h / 4)..=(y0 as usize + (bar_h * 3) / 4).min(y1 as usize - 1) {
                let row = y * frame_w as usize;
                for x in (px_start + 1)..px_end.saturating_sub(1).max(px_start + 1) {
                    let px = argb_pixels[row + x];
                    let r = ((px >> 16) & 0xFF) as i32;
                    let g = ((px >> 8) & 0xFF) as i32;
                    let b = (px & 0xFF) as i32;
                    samples += 1;
                    total_sampled += 1;

                    if r > 225 && g > 225 && b > 225 {
                        white_flash_pixels += 1;
                    } else if is_elixir_magenta(r, g, b) {
                        magenta_hits += 1;
                    } else if r < 85 && g < 85 && b < 95 {
                        dark_hits += 1;
                    }
                }
            }

            if samples > 0 {
                // If pip has mostly dark + magenta, ratio reflects fill; if unoccluded bar matches CR palette
                let valid = magenta_hits + dark_hits;
                if valid * 3 >= samples {
                    *ratio_slot = magenta_hits as f32 / samples as f32;
                } else {
                    *ratio_slot = -1.0; // Occluded / non-elixir UI pixel
                }
            }
        }

        // Occluded or white transition flash
        if total_sampled == 0 || white_flash_pixels * 2 > total_sampled {
            return self.mark_uncertain(now_ms, phase);
        }

        let occluded_pips = pip_ratios.iter().filter(|&&v| v < 0.0).count();
        if occluded_pips > 3 {
            return self.mark_uncertain(now_ms, phase);
        }

        // Count contiguous filled pips from left to right (Clash Royale fills 0..9 left->right)
        let mut filled_float = 0.0f32;
        let mut full_pips = 0u8;
        let mut saw_empty = false;
        let mut monotonic_penalty = 0.0f32;

        for &ratio in &pip_ratios {
            let r = ratio.max(0.0);
            if r >= 0.42 {
                if saw_empty {
                    monotonic_penalty += 0.25;
                } else {
                    full_pips += 1;
                    filled_float += 1.0;
                }
            } else if !saw_empty && r >= 0.12 {
                filled_float += r;
                saw_empty = true;
            } else {
                saw_empty = true;
            }
        }

        let conf = (0.96 - monotonic_penalty - (occluded_pips as f32 * 0.12)).clamp(0.0, 1.0);
        if conf < 0.60 {
            return self.mark_uncertain(now_ms, phase);
        }

        self.consecutive_uncertain = 0;
        let estimate = ElixirEstimate {
            value: filled_float.clamp(0.0, 10.0),
            integer_value: full_pips.min(10),
            confidence: conf,
            timestamp_ms: now_ms,
            phase,
            status: ObservationStatus::Valid,
        };
        self.last_estimate = estimate.clone();
        estimate
    }

    pub fn set_simulator_elixir(&mut self, exact_value: f32, phase: BattlePhase, now_ms: u64) -> ElixirEstimate {
        let clamped = exact_value.clamp(0.0, 10.0);
        let est = ElixirEstimate {
            value: clamped,
            integer_value: clamped.floor() as u8,
            confidence: 1.0,
            timestamp_ms: now_ms,
            phase,
            status: ObservationStatus::Valid,
        };
        self.last_estimate = est.clone();
        self.consecutive_uncertain = 0;
        est
    }

    fn mark_uncertain(&mut self, now_ms: u64, phase: BattlePhase) -> ElixirEstimate {
        self.consecutive_uncertain += 1;
        // Brief 1-2 frame occlusion can hold predicted regen, otherwise mark Unavailable/Uncertain
        if self.last_estimate.status == ObservationStatus::Valid && self.consecutive_uncertain <= 2 {
            let dt_s = now_ms.saturating_sub(self.last_estimate.timestamp_ms) as f32 / 1000.0;
            let pred = (self.last_estimate.value + dt_s * phase.regen_per_second()).clamp(0.0, 10.0);
            return ElixirEstimate {
                value: pred,
                integer_value: pred.floor() as u8,
                confidence: 0.65,
                timestamp_ms: now_ms,
                phase,
                status: ObservationStatus::Uncertain,
            };
        }
        let est = ElixirEstimate {
            value: 0.0,
            integer_value: 0,
            confidence: 0.0,
            timestamp_ms: now_ms,
            phase,
            status: ObservationStatus::Unavailable,
        };
        self.last_estimate = est.clone();
        est
    }
}

#[inline]
fn is_elixir_magenta(r: i32, g: i32, b: i32) -> bool {
    // Clash Royale elixir bar ranges from deep purple/magenta (#B022D8) to bright pink (#F54EF0)
    r >= 135 && b >= 145 && g <= ((r + b) * 38) / 100
}

#[cfg(test)]
mod tests {
    use super::*;

    fn make_synthetic_elixir_frame(w: u32, h: u32, roi: PixelRect, filled_pips: usize, occluded: bool) -> Vec<u32> {
        let mut buf = vec![0xFF101018u32; (w * h) as usize];
        for pip in 0..10usize {
            let px0 = roi.x as usize + (pip * roi.w as usize) / 10;
            let px1 = roi.x as usize + ((pip + 1) * roi.w as usize) / 10;
            let color = if occluded {
                0xFFFFFFFFu32
            } else if pip < filled_pips {
                0xFFD936E8u32
            } else {
                0xFF1E1E28u32
            };
            for y in roi.y..(roi.y + roi.h) {
                for x in px0..px1 {
                    buf[y as usize * w as usize + x] = color;
                }
            }
        }
        buf
    }

    #[test]
    fn recognizes_full_range_of_elixir_and_handles_occlusion() {
        let roi = PixelRect { x: 248, y: 2262, w: 780, h: 42 };
        for expected in 0..=10usize {
            let mut est = ElixirEstimator::new();
            let frame = make_synthetic_elixir_frame(1080, 2340, roi, expected, false);
            let obs = est.observe_from_frame(&frame, 1080, 2340, roi, BattlePhase::Normal1x, 1000);
            assert_eq!(obs.status, ObservationStatus::Valid);
            assert_eq!(obs.integer_value, expected as u8);
            assert!(obs.confidence >= 0.85);
        }

        let mut est = ElixirEstimator::new();
        let bad = make_synthetic_elixir_frame(1080, 2340, roi, 5, true);
        let obs = est.observe_from_frame(&bad, 1080, 2340, roi, BattlePhase::Normal1x, 1000);
        assert_eq!(obs.status, ObservationStatus::Unavailable);
    }
}
