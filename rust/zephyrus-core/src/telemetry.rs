use serde::{Deserialize, Serialize};
use std::collections::VecDeque;

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "snake_case")]
pub enum PipelineStage {
    SpeechOnset,
    SpeechEndpoint,
    RecognitionComplete,
    IntentComplete,
    ValidationComplete,
    ActionSubmitted,
    ActionComplete,
    VerificationComplete,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct LatencyBreakdown {
    pub command_id: u64,
    pub speech_onset_ms: u64,
    pub speech_endpoint_ms: u64,
    pub recognition_ms: u64,
    pub intent_ms: u64,
    pub validation_ms: u64,
    pub action_submitted_ms: u64,
    pub action_complete_ms: u64,
    pub verification_complete_ms: u64,
}

impl LatencyBreakdown {
    pub fn speech_end_to_action_ms(&self) -> Option<u64> {
        if self.speech_endpoint_ms > 0 && self.action_complete_ms > 0 && self.action_complete_ms >= self.speech_endpoint_ms {
            Some(self.action_complete_ms - self.speech_endpoint_ms)
        } else {
            None
        }
    }

    pub fn speech_end_to_verified_ms(&self) -> Option<u64> {
        if self.speech_endpoint_ms > 0 && self.verification_complete_ms > 0 && self.verification_complete_ms >= self.speech_endpoint_ms {
            Some(self.verification_complete_ms - self.speech_endpoint_ms)
        } else {
            None
        }
    }

    pub fn intent_duration_us(&self) -> u64 {
        self.intent_ms
    }
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct PercentileSummary {
    pub sample_count: usize,
    pub median_ms: u64,
    pub p95_ms: u64,
    pub max_ms: u64,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
pub struct LatencyMetrics {
    pub speech_to_action: PercentileSummary,
    pub speech_to_verified: PercentileSummary,
    pub intent_parse_us: PercentileSummary,
    pub last_speech_to_action_ms: Option<u64>,
    pub last_speech_to_verified_ms: Option<u64>,
}

#[derive(Debug)]
pub struct TelemetryTracker {
    samples: VecDeque<LatencyBreakdown>,
    intent_us_samples: VecDeque<u64>,
    max_samples: usize,
}

impl TelemetryTracker {
    pub fn new(max_samples: usize) -> Self {
        Self {
            samples: VecDeque::with_capacity(max_samples),
            intent_us_samples: VecDeque::with_capacity(max_samples),
            max_samples: max_samples.max(16),
        }
    }

    pub fn record_intent_us(&mut self, micros: u64) {
        if self.intent_us_samples.len() >= self.max_samples {
            self.intent_us_samples.pop_front();
        }
        self.intent_us_samples.push_back(micros);
    }

    pub fn record_command(&mut self, entry: LatencyBreakdown) {
        if self.samples.len() >= self.max_samples {
            self.samples.pop_front();
        }
        self.samples.push_back(entry);
    }

    pub fn summary(&self) -> LatencyMetrics {
        let mut action_vals: Vec<u64> = self
            .samples
            .iter()
            .filter_map(|s| s.speech_end_to_action_ms())
            .collect();
        let mut verify_vals: Vec<u64> = self
            .samples
            .iter()
            .filter_map(|s| s.speech_end_to_verified_ms())
            .collect();
        let mut intent_vals: Vec<u64> = self.intent_us_samples.iter().copied().collect();

        LatencyMetrics {
            speech_to_action: compute_percentiles(&mut action_vals),
            speech_to_verified: compute_percentiles(&mut verify_vals),
            intent_parse_us: compute_percentiles(&mut intent_vals),
            last_speech_to_action_ms: self.samples.back().and_then(|s| s.speech_end_to_action_ms()),
            last_speech_to_verified_ms: self.samples.back().and_then(|s| s.speech_end_to_verified_ms()),
        }
    }
}

fn compute_percentiles(vals: &mut [u64]) -> PercentileSummary {
    if vals.is_empty() {
        return PercentileSummary::default();
    }
    vals.sort_unstable();
    let n = vals.len();
    let median = vals[n / 2];
    let p95_idx = ((n as f64) * 0.95).ceil() as usize;
    let p95 = vals[p95_idx.saturating_sub(1).min(n - 1)];
    let max = vals[n - 1];
    PercentileSummary {
        sample_count: n,
        median_ms: median,
        p95_ms: p95,
        max_ms: max,
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn computes_real_percentiles_without_fabrication() {
        let mut tracker = TelemetryTracker::new(64);
        assert_eq!(tracker.summary().speech_to_action.sample_count, 0);

        for i in 1..=20u64 {
            tracker.record_command(LatencyBreakdown {
                command_id: i,
                speech_onset_ms: 1000,
                speech_endpoint_ms: 1500,
                action_complete_ms: 1500 + i * 15,
                verification_complete_ms: 1500 + i * 25,
                ..Default::default()
            });
        }
        let metrics = tracker.summary();
        assert_eq!(metrics.speech_to_action.sample_count, 20);
        assert_eq!(metrics.speech_to_action.max_ms, 300);
        assert!(metrics.speech_to_action.p95_ms >= metrics.speech_to_action.median_ms);
    }
}
