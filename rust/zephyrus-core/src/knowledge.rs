use serde::{Deserialize, Serialize};
use std::collections::HashMap;

#[derive(Debug, Clone, Serialize, Deserialize, PartialEq, Eq)]
pub enum CardCategory {
    Troop,
    Spell,
    Building,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct CardMetadata {
    pub id: u64,
    pub key: String,
    pub name: String,
    pub elixir: u8,
    pub category: CardCategory,
    pub rarity: String,
    pub description: String,
    pub special_cost_note: Option<String>,
    pub anywhere_deploy: bool,
}

#[derive(Debug, Deserialize)]
struct RawCardJson {
    #[serde(default)]
    id: u64,
    #[serde(default)]
    key: String,
    #[serde(default)]
    name: String,
    #[serde(default)]
    elixir: u8,
    #[serde(default, rename = "type")]
    card_type: String,
    #[serde(default)]
    rarity: String,
    #[serde(default)]
    description: String,
    #[serde(default)]
    is_evolved: bool,
}

#[derive(Debug)]
pub struct KnowledgeBase {
    cards_by_norm: HashMap<String, CardMetadata>,
    glossary: HashMap<String, String>,
    zone_descriptions: HashMap<String, String>,
}

impl Default for KnowledgeBase {
    fn default() -> Self {
        Self::new()
    }
}

impl KnowledgeBase {
    pub fn new() -> Self {
        let mut kb = Self {
            cards_by_norm: HashMap::new(),
            glossary: build_glossary(),
            zone_descriptions: build_zone_descriptions(),
        };
        kb.seed_builtin_cards();
        kb
    }

    pub fn load_card_data_json(&mut self, json: &str) -> Result<usize, String> {
        let raw: Vec<RawCardJson> =
            serde_json::from_str(json).map_err(|e| format!("Invalid card-data.json: {e}"))?;
        let mut loaded = 0usize;
        for entry in raw {
            if entry.is_evolved || entry.name.is_empty() {
                continue;
            }
            let category = match entry.card_type.to_lowercase().as_str() {
                "spell" => CardCategory::Spell,
                "building" => CardCategory::Building,
                _ => CardCategory::Troop,
            };
            let anywhere = matches!(
                entry.key.as_str(),
                "miner" | "goblin-barrel" | "graveyard" | "goblin-drill"
            ) || category == CardCategory::Spell;
            let note = match entry.key.as_str() {
                "mirror" => Some("Mirror costs one more elixir than the last card you played.".to_string()),
                "elixir-golem" => Some("Elixir Golem costs 3 elixir, and gives your opponent up to 4 elixir when defeated.".to_string()),
                "three-musketeers" => Some("Three Musketeers costs 9 elixir and can split when placed behind your King Tower.".to_string()),
                _ => None,
            };
            let norm = normalize_card_key(&entry.name);
            self.cards_by_norm.insert(
                norm,
                CardMetadata {
                    id: entry.id,
                    key: entry.key,
                    name: entry.name,
                    elixir: entry.elixir,
                    category,
                    rarity: entry.rarity,
                    description: entry.description,
                    special_cost_note: note,
                    anywhere_deploy: anywhere,
                },
            );
            loaded += 1;
        }
        Ok(loaded)
    }

    pub fn get_card(&self, name: &str) -> Option<&CardMetadata> {
        self.cards_by_norm.get(&normalize_card_key(name))
    }

    pub fn effective_elixir_cost(&self, card_name: &str, last_played_cost: Option<u8>) -> Option<u8> {
        let meta = self.get_card(card_name)?;
        if meta.key == "mirror" || meta.name.eq_ignore_ascii_case("Mirror") {
            return last_played_cost.map(|c| (c + 1).min(10));
        }
        Some(meta.elixir)
    }

    pub fn explain_card(&self, name: &str) -> Option<String> {
        let card = self.get_card(name)?;
        let kind = match card.category {
            CardCategory::Troop => "troop",
            CardCategory::Spell => "spell",
            CardCategory::Building => "building",
        };
        let mut msg = if card.key == "mirror" {
            format!("{} is a {} that replays your previous card for one extra elixir.", card.name, kind)
        } else {
            format!("{} costs {} elixir and is a {} card.", card.name, card.elixir, kind)
        };
        if !card.description.is_empty() {
            msg.push(' ');
            msg.push_str(card.description.trim());
        }
        if let Some(note) = &card.special_cost_note {
            msg.push(' ');
            msg.push_str(note);
        }
        Some(msg)
    }

    pub fn explain_mechanic(&self, topic: &str) -> Option<String> {
        let norm = topic.to_lowercase();
        for (k, v) in &self.glossary {
            if norm.contains(k.as_str()) {
                return Some(v.clone());
            }
        }
        None
    }

    pub fn explain_zone(&self, zone_id: &str) -> Option<String> {
        self.zone_descriptions.get(zone_id).cloned()
    }

    pub fn all_card_names(&self) -> Vec<String> {
        self.cards_by_norm.values().map(|c| c.name.clone()).collect()
    }

    fn seed_builtin_cards(&mut self) {
        let defaults: &[(&str, &str, u8, CardCategory, bool)] = &[
            ("knight", "Knight", 3, CardCategory::Troop, false),
            ("archers", "Archers", 3, CardCategory::Troop, false),
            ("minions", "Minions", 3, CardCategory::Troop, false),
            ("arrows", "Arrows", 3, CardCategory::Spell, true),
            ("fireball", "Fireball", 4, CardCategory::Spell, true),
            ("giant", "Giant", 5, CardCategory::Troop, false),
            ("musketeer", "Musketeer", 4, CardCategory::Troop, false),
            ("mini-pekka", "Mini P.E.K.K.A", 4, CardCategory::Troop, false),
            ("valkyrie", "Valkyrie", 4, CardCategory::Troop, false),
            ("hog-rider", "Hog Rider", 4, CardCategory::Troop, false),
            ("the-log", "The Log", 2, CardCategory::Spell, true),
            ("zap", "Zap", 2, CardCategory::Spell, true),
            ("skeleton-army", "Skeleton Army", 3, CardCategory::Troop, false),
            ("cannon", "Cannon", 3, CardCategory::Building, false),
            ("mirror", "Mirror", 0, CardCategory::Spell, true),
            ("miner", "Miner", 3, CardCategory::Troop, true),
            ("goblin-barrel", "Goblin Barrel", 3, CardCategory::Spell, true),
            ("graveyard", "Graveyard", 5, CardCategory::Spell, true),
        ];
        for (idx, &(key, name, elixir, ref cat, anywhere)) in defaults.iter().enumerate() {
            self.cards_by_norm.insert(
                normalize_card_key(name),
                CardMetadata {
                    id: 26000000 + idx as u64,
                    key: key.to_string(),
                    name: name.to_string(),
                    elixir,
                    category: cat.clone(),
                    rarity: "Standard".to_string(),
                    description: String::new(),
                    special_cost_note: if key == "mirror" {
                        Some("Mirror costs one more elixir than the last card you played.".to_string())
                    } else {
                        None
                    },
                    anywhere_deploy: anywhere,
                },
            );
        }
    }
}

pub fn normalize_card_key(raw: &str) -> String {
    raw.to_lowercase()
        .chars()
        .filter(|c| c.is_ascii_alphanumeric())
        .collect()
}

fn build_glossary() -> HashMap<String, String> {
    let entries = [
        ("elixir", "Elixir is the energy resource used to deploy cards. Your bar holds up to 10 elixir and regenerates automatically over time."),
        ("double elixir", "During double elixir in the final minute, elixir regenerates twice as fast, every 1.4 seconds."),
        ("triple elixir", "During triple elixir in sudden death overtime, elixir regenerates three times faster, every 0.93 seconds."),
        ("overtime", "Overtime starts if towers are tied after three minutes. The first player to destroy a tower wins immediately."),
        ("deck", "A Clash Royale deck contains 8 cards. Four cards sit in your active hand and one next card waits in queue."),
        ("hand", "Your hand holds the 4 cards currently available to play once you have enough elixir."),
        ("cycl", "Card cycling means playing low-cost cards to rotate through your 8-card deck back to a key card."),
        ("troop", "Troop cards spawn units that walk down a lane toward enemy towers and attack targets."),
        ("spell", "Spell cards take immediate effect anywhere in the arena without walking from your side."),
        ("building", "Building cards are stationary structures placed on your side to defend or distract enemy troops."),
        ("bridge", "Bridges cross the river on the left and right lanes, connecting your arena to the enemy side."),
        ("lane", "The arena has a left lane and a right lane separated by the central river and bridged on each side."),
        ("princess tower", "Each player has two outer Princess Towers defending the left and right lanes."),
        ("king tower", "Your central King Tower wakes up if damaged or if either Princess Tower falls, and losing it ends the match."),
        ("kite", "Kiting means placing a troop near the center to pull an enemy attacker across lanes into both towers' fire."),
    ];
    entries.into_iter().map(|(k, v)| (k.to_string(), v.to_string())).collect()
}

fn build_zone_descriptions() -> HashMap<String, String> {
    let entries = [
        ("right_bridge", "The right bridge connects the right side of your arena to the enemy side."),
        ("left_bridge", "The left bridge connects the left side of your arena to the enemy side."),
        ("center", "The middle sits between both lanes near the river, useful for pulling attackers or placing defensive buildings."),
        ("behind_king", "Behind your king tower gives slow troops maximum time to walk forward while you build elixir."),
        ("behind_left", "Behind your left tower is a safe backline spot in the left lane."),
        ("behind_right", "Behind your right tower is a safe backline spot in the right lane."),
        ("front_left", "Front left places troops aggressively across the left bridge on the opponent side when unlocked."),
        ("front_right", "Front right places troops aggressively across the right bridge on the opponent side when unlocked."),
        ("my_left_tower", "Your left princess tower defends the left lane."),
        ("my_right_tower", "Your right princess tower defends the right lane."),
        ("my_king", "Your king tower sits in the center back of your arena."),
        ("opp_left_tower", "The enemy left princess tower is targeted by spells, Miner, or Goblin Barrel."),
        ("opp_right_tower", "The enemy right princess tower is targeted by spells, Miner, or Goblin Barrel."),
        ("opp_king", "The enemy king tower sits at the top center of the arena."),
    ];
    entries.into_iter().map(|(k, v)| (k.to_string(), v.to_string())).collect()
}
