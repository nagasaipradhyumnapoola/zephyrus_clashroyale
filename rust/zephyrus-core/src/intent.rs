use crate::aliases::{build_card_alias_map, compound_aliases, zone_aliases, FILLER_WORDS, NON_COMMANDS};
use crate::knowledge::{normalize_card_key, KnowledgeBase};
use serde::{Deserialize, Serialize};
use std::collections::{HashMap, HashSet};

#[derive(Debug, Clone, Copy, Serialize, Deserialize, PartialEq, Eq)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum FeedbackModePref {
    Minimal,
    Normal,
    Beginner,
    Silent,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
pub struct PlayStep {
    pub card: String,
    pub zone: Option<String>,
    pub confidence: f32,
}

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq)]
#[serde(tag = "kind", rename_all = "SCREAMING_SNAKE_CASE")]
pub enum IntentKind {
    PlayCard {
        card: String,
        zone: String,
        confidence: f32,
    },
    SequentialPlay {
        steps: Vec<PlayStep>,
        confidence: f32,
    },
    QueryHand,
    QueryElixir,
    QueryAffordable,
    ExplainCard {
        card: String,
    },
    ExplainMechanic {
        topic: String,
    },
    ExplainLocation {
        zone: String,
    },
    QueryLastCommand,
    QueryHelp,
    CancelPending,
    PauseCompanion,
    ResumeCompanion,
    SetFeedbackMode {
        mode: FeedbackModePref,
    },
    StopCompanion,
    ClarificationNeeded {
        reason: String,
        prompt: String,
        candidate_card: Option<String>,
    },
    Ignore {
        reason: String,
    },
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct IntentEnvelope {
    pub command_id: u64,
    pub session_id: u64,
    pub created_at_ms: u64,
    pub raw_transcript: String,
    pub normalized_transcript: String,
    pub confidence: f32,
    pub intent: IntentKind,
}

pub struct IntentParser {
    alias_map: HashMap<String, String>,
    zones: Vec<(&'static str, &'static str)>,
    compounds: Vec<(&'static str, (&'static str, &'static str))>,
    fillers: HashSet<&'static str>,
    non_commands: HashSet<&'static str>,
}

impl Default for IntentParser {
    fn default() -> Self {
        Self::new()
    }
}

impl IntentParser {
    pub fn new() -> Self {
        Self {
            alias_map: build_card_alias_map(),
            zones: zone_aliases(),
            compounds: compound_aliases(),
            fillers: FILLER_WORDS.iter().copied().collect(),
            non_commands: NON_COMMANDS.iter().copied().collect(),
        }
    }

    pub fn clean_transcript(&self, raw: &str) -> String {
        let mut clean = String::with_capacity(raw.len());
        let mut prev_space = true;
        for ch in raw.chars() {
            let lower = ch.to_ascii_lowercase();
            if lower.is_ascii_alphanumeric() {
                clean.push(lower);
                prev_space = false;
            } else if (lower.is_ascii_whitespace() || lower == '-' || lower == '\'') && !prev_space {
                clean.push(' ');
                prev_space = true;
            }
        }
        let trimmed = clean.trim();
        let mut deduped: Vec<&str> = Vec::new();
        for w in trimmed.split_whitespace() {
            if deduped.last().copied() != Some(w) {
                deduped.push(w);
            }
        }
        deduped.join(" ")
    }

    pub fn parse(
        &self,
        command_id: u64,
        session_id: u64,
        created_at_ms: u64,
        raw_transcript: &str,
        deck_cards: &[String],
        kb: &KnowledgeBase,
    ) -> IntentEnvelope {
        let mut normalized = self.clean_transcript(raw_transcript);

        // Handle inline corrections ("knight left scratch that fireball right bridge")
        for marker in ["scratch that ", "wait no ", "no actually ", "actually ", "i mean "] {
            if let Some(idx) = normalized.rfind(marker) {
                let tail = normalized[idx + marker.len()..].trim();
                if !tail.is_empty() {
                    normalized = tail.to_string();
                    break;
                }
            }
        }

        let intent = self.classify_normalized(&normalized, deck_cards, kb);
        let confidence = match &intent {
            IntentKind::PlayCard { confidence, .. } => *confidence,
            IntentKind::SequentialPlay { confidence, .. } => *confidence,
            IntentKind::Ignore { .. } => 0.0,
            IntentKind::ClarificationNeeded { .. } => 0.4,
            _ => 1.0,
        };

        IntentEnvelope {
            command_id,
            session_id,
            created_at_ms,
            raw_transcript: raw_transcript.to_string(),
            normalized_transcript: normalized,
            confidence,
            intent,
        }
    }

    fn classify_normalized(
        &self,
        text: &str,
        deck_cards: &[String],
        kb: &KnowledgeBase,
    ) -> IntentKind {
        if text.len() < 2 {
            return IntentKind::Ignore {
                reason: "Empty or too short".to_string(),
            };
        }

        let words_all: Vec<&str> = text.split_whitespace().collect();
        if words_all.is_empty()
            || words_all
                .iter()
                .all(|w| self.non_commands.contains(w) || self.fillers.contains(w))
        {
            return IntentKind::Ignore {
                reason: "Non-command filler".to_string(),
            };
        }

        // Control & feedback commands
        if matches!(
            text,
            "cancel" | "cancel command" | "cancel pending" | "abort" | "never mind" | "nevermind" | "clear queue"
        ) {
            return IntentKind::CancelPending;
        }
        if matches!(text, "stop listening" | "pause" | "pause listening" | "mute" | "mute mic") {
            return IntentKind::PauseCompanion;
        }
        if matches!(text, "resume" | "resume listening" | "start listening" | "unmute") {
            return IntentKind::ResumeCompanion;
        }
        if matches!(text, "stop companion" | "shut down" | "shutdown" | "disable zephyrus") {
            return IntentKind::StopCompanion;
        }
        if matches!(text, "be quiet" | "quiet" | "silent mode" | "shut up" | "mute voice") {
            return IntentKind::SetFeedbackMode {
                mode: FeedbackModePref::Silent,
            };
        }
        if matches!(text, "minimal mode" | "brief mode") {
            return IntentKind::SetFeedbackMode {
                mode: FeedbackModePref::Minimal,
            };
        }
        if matches!(text, "resume voice feedback" | "normal mode" | "speak normally" | "voice on") {
            return IntentKind::SetFeedbackMode {
                mode: FeedbackModePref::Normal,
            };
        }
        if matches!(text, "beginner mode" | "teach me" | "explain mode") {
            return IntentKind::SetFeedbackMode {
                mode: FeedbackModePref::Beginner,
            };
        }

        // Informational queries
        if text.contains("what cards do i have")
            || text.contains("what is in my hand")
            || text.contains("whats in my hand")
            || text.contains("my hand")
            || text == "cards"
            || text == "hand"
        {
            return IntentKind::QueryHand;
        }
        if text.contains("how much elixir")
            || text.contains("my elixir")
            || text == "elixir"
            || text == "elixir count"
        {
            return IntentKind::QueryElixir;
        }
        if text.contains("what can i afford")
            || text.contains("what can i play")
            || text.contains("affordable")
        {
            return IntentKind::QueryAffordable;
        }
        if text.contains("last command") || text.contains("what happened") {
            return IntentKind::QueryLastCommand;
        }
        if matches!(text, "help" | "what can i say" | "commands" | "supported commands") {
            return IntentKind::QueryHelp;
        }

        // Location questions ("where is the right bridge", "what does middle mean")
        if text.starts_with("where is ") || text.starts_with("what does ") || text.starts_with("what is ") {
            if let (Some(zone), _) = self.extract_zone(text) {
                if text.contains("mean") || text.starts_with("where is ") {
                    return IntentKind::ExplainLocation { zone };
                }
            }
        }

        // Card / mechanic explanations
        if text.starts_with("explain ")
            || text.starts_with("what does ")
            || text.starts_with("what is ")
            || text.starts_with("tell me about ")
        {
            if text.contains("this card") {
                return IntentKind::ClarificationNeeded {
                    reason: "Ambiguous card reference".to_string(),
                    prompt: "Which card would you like me to explain?".to_string(),
                    candidate_card: None,
                };
            }
            let topic = text
                .trim_start_matches("explain ")
                .trim_start_matches("what does ")
                .trim_start_matches("what is ")
                .trim_start_matches("tell me about ")
                .trim_end_matches(" do")
                .trim_end_matches(" mean")
                .trim();
            if let Some((card, conf)) = self.match_card(topic, &kb.all_card_names(), kb) {
                if conf >= 0.72 {
                    return IntentKind::ExplainCard { card };
                }
            }
            if kb.explain_mechanic(topic).is_some() {
                return IntentKind::ExplainMechanic {
                    topic: topic.to_string(),
                };
            }
            if let (Some(zone), _) = self.extract_zone(topic) {
                return IntentKind::ExplainLocation { zone };
            }
        }

        // Sequential gameplay commands ("then", "and then", "after that")
        let normalized_sep = text
            .replace(" and then ", " then ")
            .replace(" after that ", " then ");
        let raw_segments: Vec<&str> = normalized_sep
            .split(" then ")
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .collect();

        if raw_segments.len() > 1 {
            let mut steps = Vec::with_capacity(raw_segments.len());
            let mut min_conf = 1.0f32;
            for seg in raw_segments {
                match self.parse_single_play(seg, deck_cards, kb) {
                    SinglePlayParse::Ready { card, zone, confidence } => {
                        min_conf = min_conf.min(confidence);
                        steps.push(PlayStep {
                            card,
                            zone: Some(zone),
                            confidence,
                        });
                    }
                    SinglePlayParse::NeedsLocation { card, confidence: _ } => {
                        return IntentKind::ClarificationNeeded {
                            reason: "Missing placement zone".to_string(),
                            prompt: format!("Where should I place {card}?"),
                            candidate_card: Some(card),
                        };
                    }
                    SinglePlayParse::Unmatched => {
                        return IntentKind::ClarificationNeeded {
                            reason: "Uncertain sequential command".to_string(),
                            prompt: format!("I could not confidently identify the card in '{seg}'."),
                            candidate_card: None,
                        };
                    }
                }
            }
            return IntentKind::SequentialPlay {
                steps,
                confidence: min_conf,
            };
        }

        // Single gameplay command
        match self.parse_single_play(text, deck_cards, kb) {
            SinglePlayParse::Ready { card, zone, confidence } => IntentKind::PlayCard {
                card,
                zone,
                confidence,
            },
            SinglePlayParse::NeedsLocation { card, .. } => IntentKind::ClarificationNeeded {
                reason: "Ambiguous placement".to_string(),
                prompt: format!("Where should I place {card}? Say left, right, center, or behind king."),
                candidate_card: Some(card),
            },
            SinglePlayParse::Unmatched => {
                let words: Vec<&str> = text.split_whitespace().collect();
                if words.iter().all(|w| self.fillers.contains(w)) {
                    IntentKind::Ignore {
                        reason: "Fillers only".to_string(),
                    }
                } else {
                    IntentKind::Ignore {
                        reason: "Unrecognized speech".to_string(),
                    }
                }
            }
        }
    }

    fn parse_single_play(
        &self,
        segment: &str,
        deck_cards: &[String],
        kb: &KnowledgeBase,
    ) -> SinglePlayParse {
        for &(phrase, (card, zone)) in &self.compounds {
            if segment == phrase {
                let resolved = resolve_deck_variant(card, deck_cards).unwrap_or_else(|| card.to_string());
                return SinglePlayParse::Ready {
                    card: resolved,
                    zone: zone.to_string(),
                    confidence: 0.96,
                };
            }
        }

        let clean_seg = segment.trim_start_matches("queue ").trim_start_matches("next ").trim();
        let (zone_opt, remaining) = self.extract_zone(clean_seg);
        let stripped = self.strip_fillers(&remaining);
        let card_match = self.match_card(&stripped, deck_cards, kb);

        let Some((card, conf)) = card_match else {
            return SinglePlayParse::Unmatched;
        };

        let min_conf = if card.len() <= 3 { 0.78 } else { 0.65 };
        if conf < min_conf {
            return SinglePlayParse::Unmatched;
        }

        if let Some(zone) = zone_opt {
            return SinglePlayParse::Ready {
                card,
                zone,
                confidence: conf,
            };
        }

        // Never guess location for heavy cards (5+ elixir) or ambiguous placements
        let cost = kb.get_card(&card).map(|c| c.elixir).unwrap_or(4);
        if cost >= 5 {
            SinglePlayParse::NeedsLocation { card, confidence: conf }
        } else {
            SinglePlayParse::NeedsLocation { card, confidence: conf }
        }
    }

    pub fn extract_zone(&self, text: &str) -> (Option<String>, String) {
        for &(phrase, zone_id) in &self.zones {
            if let Some(idx) = find_word_boundary(text, phrase) {
                let before = text[..idx].trim();
                let after = text[idx + phrase.len()..].trim();
                let joined = match (before.is_empty(), after.is_empty()) {
                    (true, true) => String::new(),
                    (false, true) => before.to_string(),
                    (true, false) => after.to_string(),
                    (false, false) => format!("{before} {after}"),
                };
                return (Some(zone_id.to_string()), joined);
            }
        }
        (None, text.to_string())
    }

    fn strip_fillers(&self, text: &str) -> String {
        let kept: Vec<&str> = text
            .split_whitespace()
            .filter(|w| !self.fillers.contains(w))
            .collect();
        if kept.is_empty() {
            text.to_string()
        } else {
            kept.join(" ")
        }
    }

    fn match_card(
        &self,
        text: &str,
        deck_cards: &[String],
        kb: &KnowledgeBase,
    ) -> Option<(String, f32)> {
        if text.is_empty() {
            return None;
        }

        if let Some(canon) = self.alias_map.get(text) {
            if let Some(deck_hit) = resolve_deck_variant(canon, deck_cards) {
                return Some((deck_hit, 1.0));
            }
            return Some((canon.clone(), 0.92));
        }

        let words: Vec<&str> = text.split_whitespace().collect();
        if words.len() >= 2 {
            for i in 0..words.len() - 1 {
                let bigram = format!("{} {}", words[i], words[i + 1]);
                if let Some(canon) = self.alias_map.get(&bigram) {
                    if let Some(deck_hit) = resolve_deck_variant(canon, deck_cards) {
                        return Some((deck_hit, 0.98));
                    }
                    return Some((canon.clone(), 0.90));
                }
            }
        }

        for w in &words {
            if w.len() < 2 {
                continue;
            }
            if let Some(canon) = self.alias_map.get(*w) {
                if let Some(deck_hit) = resolve_deck_variant(canon, deck_cards) {
                    return Some((deck_hit, 0.96));
                }
                return Some((canon.clone(), 0.88));
            }
        }

        // Direct normalized match against deck cards & full KB
        let text_norm = normalize_card_key(text);
        for d in deck_cards {
            if normalize_card_key(d) == text_norm {
                return Some((d.clone(), 1.0));
            }
        }
        for name in kb.all_card_names() {
            if normalize_card_key(&name) == text_norm {
                return Some((name, 0.92));
            }
        }

        // Fuzzy match (Levenshtein similarity) preferring deck cards
        let mut best: Option<(String, f32)> = None;
        for d in deck_cards {
            let d_low = d.to_lowercase();
            let sim = similarity(text, &d_low);
            if best.as_ref().map_or(true, |b| sim > b.1) {
                best = Some((d.clone(), sim));
            }
            for w in &words {
                if w.len() >= 2 {
                    let ws = similarity(w, &d_low);
                    if best.as_ref().map_or(true, |b| ws > b.1) {
                        best = Some((d.clone(), ws));
                    }
                }
            }
        }
        for (alias, canon) in &self.alias_map {
            let sim = similarity(text, alias);
            if best.as_ref().map_or(true, |b| sim > b.1) {
                let resolved = resolve_deck_variant(canon, deck_cards).unwrap_or_else(|| canon.clone());
                best = Some((resolved, sim * 0.95));
            }
            for w in &words {
                if w.len() >= 2 {
                    let ws = similarity(w, alias);
                    if best.as_ref().map_or(true, |b| ws > b.1) {
                        let resolved = resolve_deck_variant(canon, deck_cards).unwrap_or_else(|| canon.clone());
                        best = Some((resolved, ws * 0.95));
                    }
                }
            }
        }

        best.filter(|(c, s)| {
            let threshold = if c.len() <= 4 { 0.80 } else { 0.70 };
            *s >= threshold
        })
    }
}

enum SinglePlayParse {
    Ready {
        card: String,
        zone: String,
        confidence: f32,
    },
    NeedsLocation {
        card: String,
        confidence: f32,
    },
    Unmatched,
}

fn resolve_deck_variant(canon: &str, deck_cards: &[String]) -> Option<String> {
    if deck_cards.iter().any(|d| d == canon) {
        return Some(canon.to_string());
    }
    let norm = normalize_card_key(canon);
    deck_cards
        .iter()
        .find(|d| normalize_card_key(d).contains(&norm))
        .cloned()
}

fn find_word_boundary(haystack: &str, needle: &str) -> Option<usize> {
    let mut start = 0;
    while let Some(pos) = haystack[start..].find(needle) {
        let abs = start + pos;
        let left_ok = abs == 0 || !haystack.as_bytes()[abs - 1].is_ascii_alphanumeric();
        let right_idx = abs + needle.len();
        let right_ok =
            right_idx == haystack.len() || !haystack.as_bytes()[right_idx].is_ascii_alphanumeric();
        if left_ok && right_ok {
            return Some(abs);
        }
        start = abs + 1;
    }
    None
}

fn similarity(a: &str, b: &str) -> f32 {
    if a.is_empty() && b.is_empty() {
        return 1.0;
    }
    let max_len = a.len().max(b.len());
    if max_len == 0 {
        return 1.0;
    }
    let dist = levenshtein(a.as_bytes(), b.as_bytes());
    1.0 - (dist as f32 / max_len as f32)
}

fn levenshtein(a: &[u8], b: &[u8]) -> usize {
    let mut prev: Vec<usize> = (0..=b.len()).collect();
    let mut curr = vec![0; b.len() + 1];
    for (i, &ca) in a.iter().enumerate() {
        curr[0] = i + 1;
        for (j, &cb) in b.iter().enumerate() {
            let cost = if ca == cb { 0 } else { 1 };
            curr[j + 1] = (curr[j] + 1).min(prev[j + 1] + 1).min(prev[j] + cost);
        }
        std::mem::swap(&mut prev, &mut curr);
    }
    prev[b.len()]
}

#[cfg(test)]
mod tests {
    use super::*;

    fn sample_deck() -> Vec<String> {
        vec![
            "Knight".into(),
            "Valkyrie".into(),
            "Fireball".into(),
            "Giant".into(),
            "Archers".into(),
            "Arrows".into(),
            "Musketeer".into(),
            "Mini P.E.K.K.A".into(),
        ]
    }

    #[test]
    fn parses_sequential_scenario_in_exact_order() {
        let parser = IntentParser::new();
        let kb = KnowledgeBase::new();
        let env = parser.parse(
            1,
            10,
            500,
            "Drop Valkyrie in the middle, then Fireball the right bridge.",
            &sample_deck(),
            &kb,
        );
        match env.intent {
            IntentKind::SequentialPlay { steps, .. } => {
                assert_eq!(steps.len(), 2);
                assert_eq!(steps[0].card, "Valkyrie");
                assert_eq!(steps[0].zone.as_deref(), Some("center"));
                assert_eq!(steps[1].card, "Fireball");
                assert_eq!(steps[1].zone.as_deref(), Some("right_bridge"));
            }
            other => panic!("Unexpected intent: {other:?}"),
        }
    }

    #[test]
    fn handles_queries_corrections_and_non_commands() {
        let parser = IntentParser::new();
        let kb = KnowledgeBase::new();
        let deck = sample_deck();

        assert_eq!(
            parser.parse(2, 10, 510, "What cards do I have?", &deck, &kb).intent,
            IntentKind::QueryHand
        );
        assert_eq!(
            parser.parse(3, 10, 520, "How much elixir do I have?", &deck, &kb).intent,
            IntentKind::QueryElixir
        );
        assert_eq!(
            parser.parse(4, 10, 530, "What can I afford?", &deck, &kb).intent,
            IntentKind::QueryAffordable
        );
        assert_eq!(
            parser.parse(5, 10, 540, "Where is the right bridge?", &deck, &kb).intent,
            IntentKind::ExplainLocation {
                zone: "right_bridge".into()
            }
        );

        let corrected = parser.parse(
            6,
            10,
            550,
            "Play Knight on the left scratch that Fireball the right bridge",
            &deck,
            &kb,
        );
        match corrected.intent {
            IntentKind::PlayCard { card, zone, .. } => {
                assert_eq!(card, "Fireball");
                assert_eq!(zone, "right_bridge");
            }
            other => panic!("Expected corrected PlayCard, got {other:?}"),
        }

        let ambiguous = parser.parse(7, 10, 560, "Put Giant", &deck, &kb);
        assert!(matches!(ambiguous.intent, IntentKind::ClarificationNeeded { .. }));

        let noise = parser.parse(8, 10, 570, "yeah okay nice", &deck, &kb);
        assert!(matches!(noise.intent, IntentKind::Ignore { .. }));
    }
}
