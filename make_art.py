from PIL import Image, ImageDraw, ImageFont

BG = (8, 12, 24)
GOLD = (255, 196, 0)
WHITE = (240, 244, 252)

def moon(draw, cx, cy, r):
    draw.ellipse([cx - r, cy - r, cx + r, cy + r], fill=GOLD)
    draw.ellipse([cx - r * 0.15, cy - r * 1.15, cx + r * 1.35, cy + r * 0.35], fill=BG)

def stars(draw, pts, r=3):
    for (x, y) in pts:
        draw.ellipse([x - r, y - r, x + r, y + r], fill=WHITE)

# ---- launcher icon 512x512 ----
icon = Image.new("RGB", (512, 512), BG)
d = ImageDraw.Draw(icon)
moon(d, 225, 256, 130)
stars(d, [(370, 150), (415, 215), (385, 300), (120, 110)], 5)
icon.save(r"res\drawable\ic_launcher.png")

# ---- TV banner 320x180 ----
banner = Image.new("RGB", (320, 180), BG)
d = ImageDraw.Draw(banner)
moon(d, 62, 90, 38)
stars(d, [(105, 45), (118, 75), (30, 32)], 2)
try:
    font = ImageFont.truetype(r"C:\Windows\Fonts\arialbd.ttf", 30)
    font_small = ImageFont.truetype(r"C:\Windows\Fonts\arial.ttf", 16)
except Exception:
    font = ImageFont.load_default()
    font_small = font
d.text((120, 62), "Power Nap", font=font, fill=WHITE)
d.text((121, 102), "quick tidy, sleep, wake", font=font_small, fill=(170, 182, 205))
banner.save(r"res\drawable\banner.png")

print("art written")
