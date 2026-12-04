use crate::spatial::PixelRect;

/// Tracks lightweight ROI visual signatures to skip redundant ML classification
/// when card slots remain stable and fresh.
#[derive(Debug, Default)]
pub struct DeltaVisionTracker {
    slot_hashes: [u64; 5],
    slot_last_classified_ms: [u64; 5],
    pub last_frame_ms: u64,
}

#[derive(Debug, Clone)]
pub struct FrameDeltaDecision {
    pub in_battle_visual: bool,
    pub slots_to_classify: Vec<usize>,
    pub mean_luma: f32,
}

impl DeltaVisionTracker {
    pub fn reset(&mut self) {
        self.slot_hashes = [0; 5];
        self.slot_last_classified_ms = [0; 5];
        self.last_frame_ms = 0;
    }

    pub fn evaluate_frame(
        &mut self,
        argb_pixels: &[u32],
        frame_w: u32,
        frame_h: u32,
        slot_rois: &[PixelRect; 5],
        now_ms: u64,
        max_freshness_ms: u64,
    ) -> FrameDeltaDecision {
        self.last_frame_ms = now_ms;
        if frame_w == 0 || frame_h == 0 || argb_pixels.len() < (frame_w as usize * frame_h as usize) {
            return FrameDeltaDecision {
                in_battle_visual: false,
                slots_to_classify: Vec::new(),
                mean_luma: 0.0,
            };
        }

        let mut luma_sum = 0.0f32;
        let mut luma_cnt = 0usize;
        let mut sigs = [0u64; 5];

        for (idx, roi) in slot_rois.iter().enumerate() {
            let (sig, avg_luma) = sample_roi_signature(argb_pixels, frame_w, frame_h, *roi);
            sigs[idx] = sig;
            if idx == 0 || idx == 2 {
                luma_sum += avg_luma;
                luma_cnt += 1;
            }
        }

        let mean_luma = if luma_cnt > 0 { luma_sum / luma_cnt as f32 } else { 0.0 };
        // Dimmed card slots during battle (~75+) vs dark menus/loading (<55)
        let in_battle_visual = mean_luma >= 65.0;
        if !in_battle_visual {
            return FrameDeltaDecision {
                in_battle_visual: false,
                slots_to_classify: Vec::new(),
                mean_luma,
            };
        }

        let mut to_classify = Vec::with_capacity(5);
        for (idx, &sig) in sigs.iter().enumerate() {
            let changed = sig != self.slot_hashes[idx];
            let stale = now_ms.saturating_sub(self.slot_last_classified_ms[idx]) >= max_freshness_ms;
            if changed || stale || self.slot_last_classified_ms[idx] == 0 {
                self.slot_hashes[idx] = sig;
                self.slot_last_classified_ms[idx] = now_ms;
                to_classify.push(idx);
            }
        }

        FrameDeltaDecision {
            in_battle_visual: true,
            slots_to_classify: to_classify,
            mean_luma,
        }
    }
}

fn sample_roi_signature(pixels: &[u32], fw: u32, fh: u32, roi: PixelRect) -> (u64, f32) {
    let x0 = roi.x.min(fw.saturating_sub(1));
    let y0 = roi.y.min(fh.saturating_sub(1));
    let x1 = (roi.x + roi.w).min(fw);
    let y1 = (roi.y + roi.h).min(fh);
    if x1 <= x0 || y1 <= y0 {
        return (0, 0.0);
    }

    let step_x = ((x1 - x0) / 8).max(1);
    let step_y = ((y1 - y0) / 8).max(1);
    let mut hash: u64 = 14695981039346656037;
    let mut luma_total = 0u64;
    let mut count = 0u64;

    let mut y = y0;
    while y < y1 {
        let row = y as usize * fw as usize;
        let mut x = x0;
        while x < x1 {
            let px = pixels[row + x as usize];
            let r = (px >> 16) & 0xFF;
            let g = (px >> 8) & 0xFF;
            let b = px & 0xFF;
            let luma = (r + g + b) / 3;
            luma_total += luma as u64;
            count += 1;
            // Quantize to coarse 4-bit buckets so minor compression/anti-aliasing noise doesn't trigger false deltas
            let q = ((r >> 4) << 8) | ((g >> 4) << 4) | (b >> 4);
            hash ^= q as u64;
            hash = hash.wrapping_mul(1099511628211);
            x += step_x;
        }
        y += step_y;
    }
    let avg_luma = if count > 0 { luma_total as f32 / count as f32 } else { 0.0 };
    (hash, avg_luma)
}
