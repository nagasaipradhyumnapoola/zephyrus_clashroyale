use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
pub struct PixelRect {
    pub x: u32,
    pub y: u32,
    pub w: u32,
    pub h: u32,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq)]
pub struct ScreenPoint {
    pub x: f32,
    pub y: f32,
}

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq)]
pub struct ScreenGeometry {
    pub width: u32,
    pub height: u32,
    pub inset_top: u32,
    pub inset_bottom: u32,
}

impl Default for ScreenGeometry {
    fn default() -> Self {
        Self {
            width: 1080,
            height: 2340,
            inset_top: 0,
            inset_bottom: 0,
        }
    }
}

impl ScreenGeometry {
    /// Clash Royale centers a 9:16.5..19.5 playfield horizontally and scales vertically
    /// inside usable height (excluding system insets).
    pub fn safe_playfield(&self) -> (f32, f32, f32, f32) {
        let usable_h = self.height.saturating_sub(self.inset_top + self.inset_bottom).max(1) as f32;
        let full_w = self.width.max(1) as f32;
        let target_aspect = 1080.0 / 2340.0;
        let current_aspect = full_w / usable_h;
        if current_aspect > target_aspect * 1.12 {
            // Wider screens (foldables / tablets / landscape emulators) pillarbox playfield
            let play_w = usable_h * target_aspect;
            let origin_x = (full_w - play_w) * 0.5;
            (origin_x, self.inset_top as f32, play_w, usable_h)
        } else {
            (0.0, self.inset_top as f32, full_w, usable_h)
        }
    }

    pub fn is_supported(&self) -> bool {
        self.width >= 360 && self.height >= 640
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CalibratedRois {
    pub card_slots: [PixelRect; 4],
    pub next_card: PixelRect,
    pub elixir_bar: PixelRect,
    pub slot_centers: [ScreenPoint; 4],
}

pub fn compute_calibrated_rois(geom: ScreenGeometry) -> CalibratedRois {
    let (ox, oy, pw, ph) = geom.safe_playfield();

    let norm_rect = |nx: f32, ny: f32, nw: f32, nh: f32| PixelRect {
        x: (ox + nx * pw).round().max(0.0) as u32,
        y: (oy + ny * ph).round().max(0.0) as u32,
        w: (nw * pw).round().max(1.0) as u32,
        h: (nh * ph).round().max(1.0) as u32,
    };
    let norm_pt = |nx: f32, ny: f32| ScreenPoint {
        x: ox + nx * pw,
        y: oy + ny * ph,
    };

    CalibratedRois {
        card_slots: [
            norm_rect(248.0 / 1080.0, 2025.0 / 2340.0, 177.0 / 1080.0, 215.0 / 2340.0),
            norm_rect(452.0 / 1080.0, 2025.0 / 2340.0, 176.0 / 1080.0, 215.0 / 2340.0),
            norm_rect(654.0 / 1080.0, 2025.0 / 2340.0, 177.0 / 1080.0, 215.0 / 2340.0),
            norm_rect(858.0 / 1080.0, 2025.0 / 2340.0, 177.0 / 1080.0, 215.0 / 2340.0),
        ],
        next_card: norm_rect(61.0 / 1080.0, 2215.0 / 2340.0, 79.0 / 1080.0, 110.0 / 2340.0),
        // Elixir bar spans below the 4 cards across slots 0..3
        elixir_bar: norm_rect(248.0 / 1080.0, 2262.0 / 2340.0, 780.0 / 1080.0, 42.0 / 2340.0),
        slot_centers: [
            norm_pt(336.0 / 1080.0, 2132.0 / 2340.0),
            norm_pt(540.0 / 1080.0, 2132.0 / 2340.0),
            norm_pt(742.0 / 1080.0, 2132.0 / 2340.0),
            norm_pt(946.0 / 1080.0, 2132.0 / 2340.0),
        ],
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ZoneResolution {
    pub zone_id: String,
    pub point: ScreenPoint,
    pub requires_anywhere_deploy: bool,
}

pub fn resolve_zone_point(
    zone_id: &str,
    geom: ScreenGeometry,
    card_anywhere_deploy: bool,
) -> Result<ZoneResolution, String> {
    if !geom.is_supported() {
        return Err(format!("Unsupported screen dimensions {}x{}", geom.width, geom.height));
    }
    let (nx, ny, opp_only) = match zone_id {
        "left_bridge" | "left" => (240.0 / 1080.0, 950.0 / 2340.0, false),
        "right_bridge" | "right" => (840.0 / 1080.0, 950.0 / 2340.0, false),
        "center" | "middle" => (540.0 / 1080.0, 1080.0 / 2340.0, false),
        "behind_left" => (270.0 / 1080.0, 1300.0 / 2340.0, false),
        "behind_right" => (810.0 / 1080.0, 1300.0 / 2340.0, false),
        "behind_king" => (540.0 / 1080.0, 1440.0 / 2340.0, false),
        "front_left" => (270.0 / 1080.0, 820.0 / 2340.0, true),
        "front_right" => (810.0 / 1080.0, 820.0 / 2340.0, true),
        "my_left_tower" => (270.0 / 1080.0, 1370.0 / 2340.0, false),
        "my_right_tower" => (810.0 / 1080.0, 1370.0 / 2340.0, false),
        "my_king" => (540.0 / 1080.0, 1500.0 / 2340.0, false),
        "opp_left_tower" => (270.0 / 1080.0, 650.0 / 2340.0, true),
        "opp_right_tower" => (810.0 / 1080.0, 650.0 / 2340.0, true),
        "opp_king" => (540.0 / 1080.0, 540.0 / 2340.0, true),
        other => return Err(format!("Ambiguous or unsupported arena location: {other}")),
    };

    if opp_only && !card_anywhere_deploy {
        return Err(format!(
            "Zone {zone_id} is on the opponent side and requires a spell or anywhere-deploy card."
        ));
    }

    let (ox, oy, pw, ph) = geom.safe_playfield();
    Ok(ZoneResolution {
        zone_id: zone_id.to_string(),
        point: ScreenPoint {
            x: ox + nx * pw,
            y: oy + ny * ph,
        },
        requires_anywhere_deploy: opp_only,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn scales_across_aspect_ratios_and_rejects_invalid_troop_drop() {
        let std_geom = ScreenGeometry { width: 1080, height: 2340, inset_top: 0, inset_bottom: 0 };
        let res = resolve_zone_point("center", std_geom, false).unwrap();
        assert!((res.point.x - 540.0).abs() < 1.0);

        // Tablet/wide screen centers playfield instead of stretching horizontally
        let wide = ScreenGeometry { width: 1800, height: 2200, inset_top: 40, inset_bottom: 40 };
        let wide_res = resolve_zone_point("center", wide, false).unwrap();
        assert!((wide_res.point.x - 900.0).abs() < 1.0);

        // Troops cannot spawn directly onto opponent king tower
        let bad = resolve_zone_point("opp_king", std_geom, false);
        assert!(bad.is_err());

        // Spells / Miner / Barrel can target opponent tower
        let ok = resolve_zone_point("opp_king", std_geom, true);
        assert!(ok.is_ok());
    }
}
