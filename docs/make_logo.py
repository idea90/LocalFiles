# Generates the LocalFiles logo: SVG (for previews) and Android vector drawables from the same shapes.
# Same family as LocalScan: deep green tile, mint accent, warm paper, flat shapes only.
import sys, os
BG = "#145C52"
MINT = "#9FE2CF"
PAPER = "#F7F5EF"
FOLD = "#D5DDD8"
shapes = []
def add(d, fill): shapes.append((d, fill))

# Back of the folder with its tab, in mint
add("M24,33 Q24,29 28,29 L45,29 Q47,29 48.4,30.4 L53,35 L80,35 Q84,35 84,39 L84,75 Q84,79 80,79 L28,79 Q24,79 24,75 Z", MINT)
# A sheet of paper sticking out of the folder
add("M33,40 L75,40 L75,60 L33,60 Z", FOLD)
# Front of the folder, in paper
add("M24,49 Q24,45 28,45 L80,45 Q84,45 84,49 L84,75 Q84,79 80,79 L28,79 Q24,79 24,75 Z", PAPER)
# Play mark on the front: the folder opens pictures, music and video too
add("M49,54 L49,70 L62,62 Z", BG)

def body(): return '<g transform="translate(54 54) scale(1.1) translate(-54 -54)">' + "".join(f'<path d="{d}" fill="{f}"/>' for d, f in shapes) + "</g>"

def vector():
    out = ['<?xml version="1.0" encoding="utf-8"?>',
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp" android:height="108dp"',
           '    android:viewportWidth="108" android:viewportHeight="108">',
           '    <!-- Scaled so the whole mark fits inside the launcher mask safe zone. -->',
           '    <group android:scaleX="0.836" android:scaleY="0.836" android:pivotX="54" android:pivotY="54">']
    for d, f in shapes:
        out.append(f'        <path android:fillColor="{f}" android:pathData="{d}" />')
    out += ['    </group>', '</vector>']
    return "\n".join(out) + "\n"

BACKGROUND = f'''<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FF145C52" android:pathData="M0,0 L108,0 L108,108 L0,108 Z" />
</vector>
'''
ADAPTIVE = '''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_foreground" />
</adaptive-icon>
'''

repo = sys.argv[1]
res = os.path.join(repo, "app/src/main/res")
open(os.path.join(res, "drawable/ic_launcher_foreground.xml"), "w").write(vector())
open(os.path.join(res, "drawable/ic_launcher_background.xml"), "w").write(BACKGROUND)
open(os.path.join(res, "mipmap-anydpi-v26/ic_launcher.xml"), "w").write(ADAPTIVE)
open(os.path.join(repo, "docs/logo.svg"), "w").write(
    f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="512" height="512">'
    f'<rect width="108" height="108" rx="24" fill="{BG}"/>{body()}</svg>\n')
open(os.path.join(repo, "docs/logo-banner.svg"), "w").write(f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 700 200" width="1400" height="400">
<rect width="700" height="200" fill="#FFFFFF"/>
<g transform="translate(36 28) scale(1.333)"><rect width="108" height="108" rx="24" fill="{BG}"/>{body()}</g>
<text x="214" y="112" font-family="DejaVu Sans, sans-serif" font-size="64" font-weight="600" fill="{BG}">LocalFiles</text>
<text x="217" y="148" font-family="DejaVu Sans, sans-serif" font-size="20" fill="#5B6B68">Files, photos, music and video. Never online.</text>
</svg>
''')
if len(sys.argv) > 2:  # round launcher preview
    open(sys.argv[2], "w").write(
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" width="256" height="256">'
        f'<defs><clipPath id="c"><circle cx="54" cy="54" r="54"/></clipPath></defs><g clip-path="url(#c)">'
        f'<rect width="108" height="108" fill="{BG}"/><g transform="translate(54 54) scale(0.76) translate(-54 -54)">{body()}</g></g></svg>')
print("ok")
