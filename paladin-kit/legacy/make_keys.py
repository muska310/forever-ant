import json
from pathlib import Path
keys=[('jump','Jump','SPACE'),('target','Target','TAB'),('autorun','Autorun','NUMLOCK'),('bags','Bags','B'),('map','Map','M'),('chat','Chat','RETURN'),('escape','Esc','ESCAPE'),('interact','Interact','F'),('mount','Mount','H'),('character','Character','C'),('quest','Quest log','L'),('spellbook','Spellbook','P')]
keys += [('slot'+str(i+1),'Slot '+str(i+1),k) for i,k in enumerate('1234567890')]
keys += [('slot11','Slot 11','OEM_MINUS'),('slot12','Slot 12','OEM_PLUS')]
# Hex values from Windows virtual-key table; avoid parser alias differences for punctuation.
code={'SPACE':'0x20','TAB':'0x09','NUMLOCK':'0x90','RETURN':'0x0D','ESCAPE':'0x1B','OEM_MINUS':'0xBD','OEM_PLUS':'0xBB'}
for k in 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789': code[k]='0x%02X'%ord(k)
# Use the documented VK form for common keys and hex for punctuation.
data={'data':[{'id':i,'name':n,'keys':[('VK_'+k) if not k.startswith('OEM_') else code[k]]} for i,n,k in keys]}
Path(__file__).with_name('Paladin-Artemis-Keys.json').write_text(json.dumps(data,indent='\t')+'\n')
