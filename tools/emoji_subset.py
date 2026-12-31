"""Optional asset regeneration. Run with Python 3, fontTools and Debian fonts-noto-color-emoji 2.051."""
import hashlib
import re
from pathlib import Path

from fontTools import subset
from fontTools.ttLib import TTFont

base = Path(__file__).resolve().parents[1] / 'app/src/main'
source = Path('/usr/share/fonts/truetype/noto/NotoColorEmoji.ttf')
if hashlib.sha256(source.read_bytes()).hexdigest() != 'dac5c27651082d6c53dab5081f50d2022ddf6877d730fa919cf6a4fc2af22de0':
    raise ValueError("Check the font version and license before updating")
font = TTFont(source, recalcTimestamp=False)
cmap = font.getBestCmap()
tiles = (base / 'java/org/qingyu/ime/Tiles.kt').read_text().split('val symbols')[0]
items = ' '.join(re.findall(r'"([^"]+)"\.split', tiles)).split()
# Keep the ligatures for actual tiles, avoiding all permutations of families and skin tones.
sequences = {tuple(cmap[ord(c)] for c in s if c != '\ufe0f') for s in items}
needed = {s for s in sequences if len(s) > 1}
for lookup in font['GSUB'].table.LookupList.Lookup:
    if lookup.LookupType != 4:
        continue
    for subtable in lookup.SubTable:
        for first, entries in list(subtable.ligatures.items()):
            keep = [lig for lig in entries if (first, *lig.Component) in sequences]
            if keep:
                subtable.ligatures[first] = keep
                for lig in keep:
                    needed.discard((first, *lig.Component))
            else:
                del subtable.ligatures[first]
if needed:
    raise ValueError(needed)
options = subset.Options()
options.name_IDs = ['*']
job = subset.Subsetter(options=options)
job.populate(text=''.join(items))
job.subset(font)
for record in font['name'].names:
    if record.nameID in (1, 3, 4, 6):
        record.string = ('QingyuEmojiSubset' if record.nameID == 6 else 'Qingyu Emoji Subset').encode(record.getEncoding())
out = base / 'res/font/tiles.ttf'
out.parent.mkdir(exist_ok=True)
font.save(out)
print(len(items), 'tiles,', out.stat().st_size, 'bytes')
