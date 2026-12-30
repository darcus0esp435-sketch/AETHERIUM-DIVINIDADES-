#!/usr/bin/env python3
"""Genera los gráficos del resource pack para la ficha de divinidades (/divinidad) y los avisos (/divaviso).

Uso:  python3 tools/make_card_assets.py
Entrada:  tools/portraits_src/<clave>.png   (un retrato por divinidad; la clave es el campo card.portrait de identities.yml)
Salida:   resourcepack/assets/aetherium/...  (fondos, retratos, fuente de texto del diálogo, objetos invisibles, fuentes)
Requiere: Pillow (pip install pillow)

El texto de los cuadros se dibuja con una fuente de ancho fijo (5 px por carácter) cuyo juego de caracteres se lee de
DialogFont.java, para que el plugin y el pack no puedan desincronizarse.
"""
import json, os, re, sys
from PIL import Image, ImageDraw, ImageFont

S = 4                      # 4 píxeles de textura por píxel de GUI
CANVAS = 256 * S           # cada fondo ocupa 256 px de GUI de alto (height: 256)
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.join(HERE, '..', 'resourcepack', 'assets', 'aetherium')
SRC = os.path.join(HERE, 'portraits_src')
JAVA_FONT = os.path.join(HERE, '..', 'src', 'main', 'java', 'com', 'aetherium', 'divinidades', 'core', 'card', 'DialogFont.java')

BG = (26, 19, 48, 255); PANEL = (33, 26, 63, 255); LAV = (141, 120, 214, 255); GOLD = (184, 150, 74, 255)
BTN = (43, 32, 80, 255); BTN_LINE = (111, 91, 181, 255); TEXT = (230, 220, 255, 255)
BUTTONS = [("Contrato", (201, 169, 110)), ("Aceptar", (89, 211, 107)), ("Renovar", (111, 179, 255)),
           ("Rechazar", (224, 108, 108)), ("Cancelar", (192, 90, 143)), ("Recibir sello", (232, 193, 74)),
           ("Estigma", (181, 140, 255)), None, ("Cerrar", (216, 108, 196))]

# Fuente de diálogo: celda de 16x64 px de textura = 4x16 px de GUI; el glifo ocupa las 24 filas inferiores.
CELL_W, CELL_H, COLS, ROWS = 16, 64, 16, 8
LINE_PITCH, FIRST_TOP, LINES, TITLE_TOP, FONT_HEIGHT = 7, 22, 7, 7, 16

def java_hash(s):
    h = 0
    for ch in s: h = (31 * h + ord(ch)) & 0xFFFFFFFF
    return h - 0x100000000 if h >= 0x80000000 else h

def glyph(key):  # debe coincidir con CardInventory.portraitGlyph
    return chr(0xE200 + (java_hash(key) % 0x1000))

def charset():
    src = open(JAVA_FONT, encoding='utf-8').read()
    m = re.search(r'CHARSET = "((?:\\.|[^"\\])*)"', src)
    if not m: sys.exit("No se encontró CHARSET en DialogFont.java")
    return json.loads('"' + m.group(1) + '"')

def r(d, box, fill=None, outline=None, radius=2, width=1):
    x0, y0, x1, y1 = [v * S for v in box]
    d.rounded_rectangle((x0, y0, x1 - 1, y1 - 1), radius=radius * S, fill=fill, outline=outline, width=width * S)

def font(size, bold=True, mono=False):
    name = ('DejaVuSansMono' if mono else 'DejaVuSans') + ('-Bold.ttf' if bold else '.ttf')
    for base in ('/usr/share/fonts/truetype/dejavu/', '/usr/share/fonts/dejavu/'):
        if os.path.exists(base + name): return ImageFont.truetype(base + name, size)
    return ImageFont.load_default()

def frame(d, height):
    # Recuadro opaco (radio 0) para tapar por completo el fondo gris de Minecraft.
    d.rectangle((0, 0, 176*S - 1, height*S - 1), fill=BG); d.rectangle((0, 0, 176*S - 1, height*S - 1), outline=LAV, width=S)
    r(d, (2, 2, 174, height - 2), None, GOLD, 0, 1)
    d.polygon([(88*S, 4*S), (92*S, 8*S), (88*S, 12*S), (84*S, 8*S)], fill=GOLD)
    d.line((12*S, 8*S, 80*S, 8*S), fill=LAV, width=S); d.line((96*S, 8*S, 164*S, 8*S), fill=LAV, width=S)

def portrait_frame(d):
    r(d, (8, 18, 62, 72), (36, 26, 69, 255), LAV, 2, 1)
    star = [(35*S, 30*S), (37*S, 41*S), (48*S, 45*S), (37*S, 49*S), (35*S, 60*S), (33*S, 49*S), (22*S, 45*S), (33*S, 41*S)]
    d.polygon(star, fill=(90, 70, 150, 255))

def text_box(d):
    r(d, (64, 20, 170, 72), PANEL, LAV, 2, 1)

def button(d, x0, y0, label, color):
    r(d, (x0 + 1, y0 + 1, x0 + 53, y0 + 17), BTN, BTN_LINE, 2, 1)
    cx, cy = (x0 + 9) * S, (y0 + 9) * S
    d.ellipse((cx - 4*S, cy - 4*S, cx + 4*S, cy + 4*S), fill=color + (255,), outline=(255, 255, 255, 120))
    d.text(((x0 + 16) * S, (y0 + 9) * S), label, font=font(int(4.6 * S)), fill=TEXT, anchor='lm')

def lower_panel(d, top, bottom):
    # Zona del inventario del jugador: un panel liso, sin cuadros dibujados.
    r(d, (4, top, 172, bottom), (21, 15, 40, 255), (91, 74, 154, 255), 1, 1)

def card_background():
    im = Image.new('RGBA', (CANVAS, CANVAS), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    frame(d, 222); portrait_frame(d); text_box(d)
    for i, b in enumerate(BUTTONS):
        x0, y0 = 8 + (i % 3) * 54, 72 + (i // 3) * 18
        if b is None:
            d.polygon([((x0+27)*S, (y0+4)*S), ((x0+31)*S, (y0+9)*S), ((x0+27)*S, (y0+14)*S), ((x0+23)*S, (y0+9)*S)], fill=GOLD)
        else: button(d, x0, y0, *b)
    lower_panel(d, 130, 218)
    return im

def notice_background():
    im = Image.new('RGBA', (CANVAS, CANVAS), (0, 0, 0, 0)); d = ImageDraw.Draw(im)
    frame(d, 186); portrait_frame(d); text_box(d)
    button(d, 26, 72, "Aceptar", (89, 211, 107)); button(d, 98, 72, "Rechazar", (224, 108, 108))
    lower_panel(d, 94, 182)
    return im

def dialog_font_atlas(chars):
    if len(chars) > COLS * ROWS: sys.exit("Demasiados caracteres para la rejilla de la fuente")
    atlas = Image.new('RGBA', (COLS * CELL_W, ROWS * CELL_H), (0, 0, 0, 0)); d = ImageDraw.Draw(atlas)
    f = font(22, True, True)   # ancho fijo: cada carácter cabe en su celda sin tocar a los vecinos
    for i, ch in enumerate(chars):
        cx, cy = (i % COLS) * CELL_W, (i // COLS) * CELL_H
        if ch != ' ': d.text((cx + 2, cy + 40 + 18), ch, font=f, fill=(255, 255, 255, 255), anchor='ls')
        # Un píxel casi invisible en el borde derecho fija el ancho de cada carácter (fuente de ancho fijo).
        atlas.putpixel((cx + CELL_W - 1, cy + CELL_H - 1), (255, 255, 255, 1))
    return atlas, [''.join(chars[r * COLS:(r + 1) * COLS]).ljust(COLS, '\u0000') for r in range(ROWS)]

def portrait_canvas(path):
    art = Image.open(path).convert('RGBA'); side = min(art.size)
    art = art.crop(((art.width - side)//2, (art.height - side)//2, (art.width + side)//2, (art.height + side)//2)).resize((54*S, 54*S), Image.LANCZOS)
    im = Image.new('RGBA', (CANVAS, CANVAS), (0, 0, 0, 0)); im.paste(art, (8*S, 18*S), art)
    ImageDraw.Draw(im).rounded_rectangle((8*S, 18*S, 62*S - 1, 72*S - 1), radius=2*S, outline=LAV, width=S)
    return im

def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True); open(path, 'w', encoding='utf-8').write(text)

def main():
    card = os.path.join(ROOT, 'textures', 'gui', 'divinities', 'card'); os.makedirs(os.path.join(card, 'portraits'), exist_ok=True)
    card_background().save(os.path.join(card, 'background.png'))
    notice_background().save(os.path.join(card, 'notice.png'))
    atlas, rows = dialog_font_atlas(charset())
    atlas.save(os.path.join(card, 'dialog_font.png'))

    spaces = {}
    for p in (1, 2, 4, 8, 16, 32, 64, 128): spaces[chr(0xF800 + p)] = -p; spaces[chr(0xF900 + p)] = p
    providers = [{"type": "space", "advances": spaces},
                 {"type": "bitmap", "file": "aetherium:gui/divinities/card/background.png", "ascent": 13, "height": 256, "chars": ["\uE100"]},
                 {"type": "bitmap", "file": "aetherium:gui/divinities/card/notice.png", "ascent": 13, "height": 256, "chars": ["\uE101"]}]
    seen = {}
    if os.path.isdir(SRC):
        for name in sorted(os.listdir(SRC)):
            stem, ext = os.path.splitext(name)
            if ext.lower() != '.png': continue
            key = stem.lower(); g = glyph(key)
            if g in seen: sys.exit(f"Colisión de glifos entre '{key}' y '{seen[g]}': renombra uno de los retratos.")
            seen[g] = key
            portrait_canvas(os.path.join(SRC, name)).save(os.path.join(card, 'portraits', key + '.png'))
            providers.append({"type": "bitmap", "file": f"aetherium:gui/divinities/card/portraits/{key}.png", "ascent": 13, "height": 256, "chars": [g]})
    write(os.path.join(ROOT, 'font', 'divinity_card.json'), json.dumps({"providers": providers}, ensure_ascii=True, indent=2))

    # Una fuente por línea de texto: solo cambia el ascent (la posición vertical). Debe coincidir con DialogFont.fontName.
    def dialog(name, visible_top):
        write(os.path.join(ROOT, 'font', name + '.json'), json.dumps({"providers": [{"type": "bitmap",
              "file": "aetherium:gui/divinities/card/dialog_font.png", "ascent": 23 - visible_top, "height": FONT_HEIGHT, "chars": rows}]}, ensure_ascii=True, indent=2))
    dialog('dialog_t', TITLE_TOP)
    for k in range(LINES): dialog(f'dialog_{k}', FIRST_TOP + LINE_PITCH * k)

    tex = os.path.join(ROOT, 'textures', 'item'); os.makedirs(tex, exist_ok=True)
    Image.new('RGBA', (16, 16), (0, 0, 0, 0)).save(os.path.join(tex, 'card_blank.png'))
    Image.new('RGBA', (16, 16), (0, 0, 0, 150)).save(os.path.join(tex, 'card_dim.png'))
    for n in ('card_blank', 'card_dim'):
        write(os.path.join(ROOT, 'models', 'item', n + '.json'), json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": f"aetherium:item/{n}"}}, indent=2))
        write(os.path.join(ROOT, 'items', n + '.json'), json.dumps({"model": {"type": "minecraft:model", "model": f"aetherium:item/{n}"}}, indent=2))
    print("Fondos, fuente de diálogo, objetos y fuentes generados; retratos:", len(seen))

if __name__ == '__main__':
    main()
