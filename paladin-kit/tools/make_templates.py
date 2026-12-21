#!/usr/bin/env python3
"""Regenerate layouts/paladin.layout.json and layouts/blank.layout.json. Usage: python make_templates.py layouts"""
import json, sys
def r(v): return round(v, 4)
cols, x0, cw, gap = 6, 0.02, 0.152, 0.0124
rows = [(0.13, 0.20), (0.35, 0.20)]
pages_spec = [
 ("ret", "I · Ret", [], ["Judgement","Seal","Crusader Strike","Exorcism","Hammer","Consecration","Holy Light","Flash of Light","Cleanse","Bubble","Freedom","Trinket"],
  ["✦","☀","⚔","✧","◆","✚","✚","✦","✧","◇","✺","◆"]),
 ("prot", "II · Prot", ["CTRL"], ["Judgement","Seal","Holy Shield","Consecration","Taunt","Hammer","Holy Light","Flash of Light","Cleanse","Bubble","Defend","Trinket"],
  ["✦","☀","⛨","✚","!","◆","✚","✦","✧","◇","⛨","◆"]),
 ("utility", "III · Utility", ["ALT"], ["Blessing","Aura","Heal","Cleanse","Freedom","Bubble","Mount","Food","Drink","Potion","Trinket","Utility"],
  ["✦","☀","✚","✧","✺","◇","➤","+","~","+","◆","✦"]),
]
keys = ["1","2","3","4","5","6","7","8","9","0","MINUS","EQUALS"]
pages = []
for pid, label, mods, names, syms in pages_spec:
    els = []
    for i in range(12):
        y, h = rows[i // 6]
        els.append({"id": f"{pid}-a{i+1}", "type": "button", "style": "ability", "label": names[i], "symbol": syms[i],
                    "binding": {"keys": mods + [keys[i]]},
                    "x": r(x0 + (i % 6) * (cw + gap)), "y": y, "w": cw, "h": h})
    pages.append({"id": pid, "label": label, "elements": els})
shared = []
for i, (pid, label, *_ ) in enumerate(pages_spec):
    shared.append({"id": f"tab-{pid}", "type": "page_switch", "label": label, "target": pid,
                   "x": [0.02, 0.20, 0.38][i], "y": 0.015, "w": [0.17, 0.17, 0.20][i], "h": 0.09})
shared.append({"id": "move", "type": "joystick", "keys": {"up":"W","down":"S","left":"A","right":"D"},
               "deadzone": 0.18, "directions": 8, "x": 0.04, "y": 0.58, "w": r(0.40/1.8), "h": 0.40})
util = [("Jump","SPACE"),("Target","TAB"),("Autorun","NUM_LOCK"),("Bags","B"),("Map","M"),("Chat",None),("Esc","ESCAPE"),("Interact","F")]
for i,(lab,k) in enumerate(util):
    shared.append({"id": "u-"+lab.lower(), "type": "button", "style": "utility", "label": lab, "binding": {"keys": [k]} if k else {"action": "keyboard"},
                   "x": [0.31, 0.475][i % 2], "y": [0.58, 0.68, 0.78, 0.88][i // 2], "w": 0.155, "h": 0.09})
shared.append({"id": "look", "type": "trackpad", "label": "LOOK", "symbol": "◉", "dragButton": "RIGHT", "tapButton": "NONE",
               "sensitivity": 1.0, "invertY": False, "x": 0.66, "y": 0.58, "w": 0.32, "h": 0.39})
layout = {"schemaVersion": 1, "id": "template.paladin", "name": "Paladin (Ret / Prot / Utility)", "game": "World of Warcraft",
          "aspect": 1.8, "theme": "classic-red-gold",
          "settings": {"haptics": True, "controllerArea": {"mode": "auto", "fraction": 0.5}},
          "sharedElements": shared, "pages": pages}
blank = {"schemaVersion": 1, "id": "template.blank", "name": "Blank", "game": "", "aspect": 1.8, "theme": "classic-red-gold",
         "settings": {"haptics": True, "controllerArea": {"mode": "auto", "fraction": 0.5}},
         "sharedElements": [
            {"id": "move", "type": "joystick", "keys": {"up":"W","down":"S","left":"A","right":"D"}, "x": 0.04, "y": 0.3, "w": r(0.6/1.8), "h": 0.6},
            {"id": "look", "type": "trackpad", "label": "LOOK", "dragButton": "RIGHT", "x": 0.62, "y": 0.3, "w": 0.34, "h": 0.6}],
         "pages": [{"id": "main", "label": "Main", "elements": []}]}
out = sys.argv[1]
json.dump(layout, open(out + "/paladin.layout.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
json.dump(blank, open(out + "/blank.layout.json", "w", encoding="utf-8"), indent=2, ensure_ascii=False)
