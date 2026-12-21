#!/usr/bin/env python3
"""Generate the class starter layouts in layouts/classes/ (bundled in the app as templates).

Usage: python tools/make_class_templates.py layouts/classes

Each class gets two pages of 12 buttons:
  I  - Rotation: main action bar keys 1-0, -, =
  II - Utility:  Shift+1 .. Shift+=
plus the shared joystick, LOOK pad (drag to turn, pinch to zoom) and utility buttons.
Labels are spell names and symbols are plain text: no game art. Players bind the keys in WoW
(or remap the buttons in the in-app editor) to match their own bars.
"""
import json
import sys
from pathlib import Path

KEYS = ["1", "2", "3", "4", "5", "6", "7", "8", "9", "0", "MINUS", "EQUALS"]
SYM_ROT = ["⚔", "✦", "✧", "◆", "☀", "✺", "⚔", "✦", "✧", "◆", "☀", "✺"]
SYM_UTIL = ["✚", "⛨", "➤", "◇", "✦", "☀", "✚", "⛨", "➤", "◇", "✦", "☀"]

CLASSES = {
    "Warrior": (
        ["Heroic Strike", "Rend", "Overpower", "Execute", "Mortal Strike", "Cleave",
         "Sunder Armor", "Revenge", "Shield Block", "Shield Slam", "Whirlwind", "Slam"],
        ["Charge", "Intercept", "Hamstring", "Pummel", "Shield Bash", "Battle Shout",
         "Demo Shout", "Thunder Clap", "Taunt", "Berserker Rage", "Bloodrage", "Intim. Shout"]),
    "Paladin": (
        ["Judgement", "Seal of Right.", "Seal of Command", "Seal of Crusader", "Exorcism", "Consecration",
         "Hammer of Justice", "Holy Light", "Flash of Light", "Holy Shield", "Hammer of Wrath", "Lay on Hands"],
        ["Bless. of Might", "Bless. of Wisdom", "Bless. of Kings", "Bless. of Salv.", "Bless. of Prot.", "Bless. of Freedom",
         "Divine Shield", "Divine Prot.", "Cleanse", "Devotion Aura", "Retri. Aura", "Righteous Fury"]),
    "Hunter": (
        ["Auto Shot", "Arcane Shot", "Serpent Sting", "Multi-Shot", "Aimed Shot", "Hunter's Mark",
         "Raptor Strike", "Mongoose Bite", "Wing Clip", "Concussive Shot", "Rapid Fire", "Scatter Shot"],
        ["Aspect: Hawk", "Aspect: Monkey", "Aspect: Cheetah", "Call Pet", "Mend Pet", "Pet Attack",
         "Feign Death", "Freezing Trap", "Frost Trap", "Disengage", "Tranq Shot", "Tracking"]),
    "Rogue": (
        ["Sinister Strike", "Eviscerate", "Slice and Dice", "Backstab", "Ambush", "Garrote",
         "Cheap Shot", "Kidney Shot", "Gouge", "Rupture", "Expose Armor", "Riposte"],
        ["Stealth", "Sprint", "Evasion", "Kick", "Vanish", "Blind",
         "Sap", "Feint", "Pick Pocket", "Distract", "Blade Flurry", "Adrenaline Rush"]),
    "Priest": (
        ["Smite", "Mind Blast", "SW: Pain", "Mind Flay", "Holy Fire", "Flash Heal",
         "Heal", "Renew", "PW: Shield", "Prayer of Healing", "Dispel Magic", "Psychic Scream"],
        ["PW: Fortitude", "Inner Fire", "Shadow Prot.", "Cure Disease", "Fade", "Resurrection",
         "Shadowform", "Mind Control", "Shoot (Wand)", "Abolish Disease", "Divine Spirit", "Inner Focus"]),
    "Shaman": (
        ["Lightning Bolt", "Chain Lightning", "Earth Shock", "Flame Shock", "Frost Shock", "Stormstrike",
         "Healing Wave", "Lesser Heal. Wave", "Chain Heal", "Lightning Shield", "Purge", "Weapon Imbue"],
        ["Searing Totem", "Str. of Earth", "Stoneskin Totem", "Windfury Totem", "Grace of Air", "Mana Spring",
         "Healing Stream", "Tremor Totem", "Grounding Totem", "Ghost Wolf", "Cure Poison", "Ancestral Spirit"]),
    "Mage": (
        ["Frostbolt", "Fireball", "Arcane Missiles", "Fire Blast", "Frost Nova", "Cone of Cold",
         "Arcane Explosion", "Blizzard", "Flamestrike", "Scorch", "Counterspell", "Polymorph"],
        ["Arcane Intellect", "Frost Armor", "Mana Shield", "Ice Block", "Blink", "Evocation",
         "Conjure Water", "Conjure Food", "Remove Curse", "Slow Fall", "Ice Barrier", "Teleport"]),
    "Warlock": (
        ["Shadow Bolt", "Corruption", "Curse of Agony", "Immolate", "Drain Life", "Drain Soul",
         "Life Tap", "Fear", "Searing Pain", "Shadowburn", "Death Coil", "Howl of Terror"],
        ["Summon Imp", "Summon Voidwalker", "Summon Succubus", "Summon Felhunter", "Demon Armor", "Health Funnel",
         "Healthstone", "Soulstone", "Curse of Weakness", "Curse of Tongues", "Banish", "Ritual of Summ."]),
    "Druid": (
        ["Wrath", "Moonfire", "Starfire", "Insect Swarm", "Entangling Roots", "Rejuvenation",
         "Regrowth", "Healing Touch", "Faerie Fire", "Innervate", "Mark of the Wild", "Thorns"],
        ["Bear Form", "Cat Form", "Travel Form", "Aquatic Form", "Maul / Claw", "Swipe / Rip",
         "Growl / Shred", "Prowl", "Dash", "Bash", "Remove Curse", "Rebirth"]),
}


def r(v):
    return round(v, 4)


def page(pid, label, mods, names, syms):
    cw, gap, x0 = 0.152, 0.0124, 0.02
    els = []
    for i, name in enumerate(names):
        y = 0.13 if i < 6 else 0.35
        els.append({"id": f"{pid}-{i + 1}", "type": "button", "style": "ability", "label": name, "symbol": syms[i],
                    "binding": {"keys": mods + [KEYS[i]]},
                    "x": r(x0 + (i % 6) * (cw + gap)), "y": y, "w": cw, "h": 0.2})
    return {"id": pid, "label": label, "elements": els}


def shared():
    s = [
        {"id": "tab-rotation", "type": "page_switch", "label": "I · Rotation", "target": "rotation",
         "x": 0.02, "y": 0.015, "w": 0.22, "h": 0.09},
        {"id": "tab-utility", "type": "page_switch", "label": "II · Utility", "target": "utility",
         "x": 0.25, "y": 0.015, "w": 0.22, "h": 0.09},
        {"id": "move", "type": "joystick", "keys": {"up": "W", "down": "S", "left": "A", "right": "D"},
         "deadzone": 0.18, "directions": 8, "x": 0.04, "y": 0.58, "w": r(0.40 / 1.8), "h": 0.40},
    ]
    util = [("Jump", {"keys": ["SPACE"]}), ("Target", {"keys": ["TAB"]}), ("Autorun", {"keys": ["NUM_LOCK"]}),
            ("Bags", {"keys": ["B"]}), ("Map", {"keys": ["M"]}), ("Chat", {"action": "keyboard"}),
            ("Esc", {"keys": ["ESCAPE"]}), ("Interact", {"keys": ["F"]})]
    for i, (lab, binding) in enumerate(util):
        s.append({"id": "u-" + lab.lower(), "type": "button", "style": "utility", "label": lab, "binding": binding,
                  "x": [0.31, 0.475][i % 2], "y": [0.58, 0.68, 0.78, 0.88][i // 2], "w": 0.155, "h": 0.09})
    s.append({"id": "look", "type": "trackpad", "label": "LOOK", "symbol": "◉", "dragButton": "RIGHT",
              "tapButton": "NONE", "sensitivity": 1.0, "invertY": False,
              "x": 0.66, "y": 0.58, "w": 0.32, "h": 0.39})
    return s


def main() -> int:
    out = Path(sys.argv[1] if len(sys.argv) > 1 else "layouts/classes")
    out.mkdir(parents=True, exist_ok=True)
    for cls, (rot, util) in CLASSES.items():
        assert len(rot) == 12 and len(util) == 12, cls
        layout = {"schemaVersion": 1, "id": "template." + cls.lower(), "name": cls + " starter",
                  "game": "World of Warcraft", "aspect": 1.8, "theme": "classic-red-gold",
                  "settings": {"haptics": True, "controllerArea": {"mode": "auto", "fraction": 0.5}},
                  "sharedElements": shared(),
                  "pages": [page("rotation", "I · Rotation", [], rot, SYM_ROT),
                            page("utility", "II · Utility", ["SHIFT"], util, SYM_UTIL)]}
        path = out / (cls.lower() + ".layout.json")
        path.write_bytes((json.dumps(layout, indent=2, ensure_ascii=False) + "\n").encode("utf-8"))
        print("wrote", path)
    return 0


if __name__ == "__main__":
    sys.exit(main())
