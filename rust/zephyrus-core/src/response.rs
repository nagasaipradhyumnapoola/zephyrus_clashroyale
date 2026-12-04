use crate::intent::FeedbackModePref;
use crate::knowledge::KnowledgeBase;
use serde::Serialize;

#[derive(Debug, Clone, Copy, Serialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum SpeechPriority {
    Urgent,
    Normal,
    Info,
}

#[derive(Debug, Clone, Serialize)]
pub struct SpokenUtterance {
    pub text: String,
    pub priority: SpeechPriority,
    pub dedupe_key: String,
    pub ttl_ms: u64,
}

pub struct EchoResponseEngine;

impl EchoResponseEngine {
    pub fn format_hand_response(
        hand: &[Option<String>; 4],
        mode: FeedbackModePref,
    ) -> Option<SpokenUtterance> {
        if mode == FeedbackModePref::Silent {
            return None;
        }
        let known: Vec<String> = hand.iter().filter_map(|c| c.clone()).collect();
        if known.is_empty() {
            return Some(SpokenUtterance {
                text: "I cannot currently read your hand clearly.".to_string(),
                priority: SpeechPriority::Normal,
                dedupe_key: "hand_unknown".to_string(),
                ttl_ms: 4000,
            });
        }
        let joined = if known.len() > 1 {
            let last = known.last().unwrap();
            let head = &known[..known.len() - 1];
            format!("{}, and {}", head.join(", "), last)
        } else {
            known[0].clone()
        };
        let text = if mode == FeedbackModePref::Beginner {
            format!("In your active hand you have {joined}. Say a card name and lane to deploy it.")
        } else {
            format!("You have {joined}.")
        };
        Some(SpokenUtterance {
            text,
            priority: SpeechPriority::Normal,
            dedupe_key: "query_hand".to_string(),
            ttl_ms: 5000,
        })
    }

    pub fn format_elixir_response(
        elixir: Option<u8>,
        confident: bool,
        mode: FeedbackModePref,
    ) -> Option<SpokenUtterance> {
        if mode == FeedbackModePref::Silent {
            return None;
        }
        let text = match (elixir, confident) {
            (Some(val), true) => {
                if mode == FeedbackModePref::Beginner {
                    format!("You have {val} elixir available out of 10 maximum.")
                } else {
                    format!("You have {val} elixir.")
                }
            }
            _ => "I could not reliably determine your current elixir.".to_string(),
        };
        Some(SpokenUtterance {
            text,
            priority: SpeechPriority::Normal,
            dedupe_key: "query_elixir".to_string(),
            ttl_ms: 3500,
        })
    }

    pub fn format_affordable_response(
        hand: &[Option<String>; 4],
        elixir: Option<u8>,
        confident: bool,
        last_played_cost: Option<u8>,
        kb: &KnowledgeBase,
        mode: FeedbackModePref,
    ) -> Option<SpokenUtterance> {
        if mode == FeedbackModePref::Silent {
            return None;
        }
        if !confident || elixir.is_none() {
            return Some(SpokenUtterance {
                text: "I cannot determine affordable cards until elixir is clearly visible.".to_string(),
                priority: SpeechPriority::Normal,
                dedupe_key: "affordable_unknown".to_string(),
                ttl_ms: 3500,
            });
        }
        let avail = elixir.unwrap();
        let mut affordable = Vec::new();
        for slot in hand.iter().flatten() {
            if let Some(cost) = kb.effective_elixir_cost(slot, last_played_cost) {
                if cost <= avail {
                    affordable.push(format!("{slot} ({cost})"));
                }
            }
        }
        let text = if affordable.is_empty() {
            format!("At {avail} elixir, none of your visible cards are affordable yet.")
        } else {
            format!("With {avail} elixir you can afford {}.", affordable.join(", "))
        };
        Some(SpokenUtterance {
            text,
            priority: SpeechPriority::Normal,
            dedupe_key: "query_affordable".to_string(),
            ttl_ms: 4000,
        })
    }

    pub fn format_help(mode: FeedbackModePref) -> Option<SpokenUtterance> {
        if mode == FeedbackModePref::Silent {
            return None;
        }
        let text = if mode == FeedbackModePref::Beginner {
            "Say a card and lane like Play Knight on the left, chain moves with then, or ask What cards do I have, How much elixir do I have, or Explain Valkyrie."
        } else {
            "Say card and zone, chain with then, ask hand or elixir, or say cancel or pause."
        };
        Some(SpokenUtterance {
            text: text.to_string(),
            priority: SpeechPriority::Normal,
            dedupe_key: "help".to_string(),
            ttl_ms: 6000,
        })
    }
}
