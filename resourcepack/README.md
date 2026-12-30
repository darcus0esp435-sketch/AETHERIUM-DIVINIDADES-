# Resource pack de AETHERIUM-DIVINIDADES
Contiene los iconos de los avisos divinos y la fuente `aetherium:divinities`.

- `assets/aetherium/textures/gui/divinities/behavior/` — observation, mockery, interest, surprise, anger, amusement
- `assets/aetherium/textures/gui/divinities/relationships/` — pact, invitation, bond, rupture, rivalry, recognition
- `assets/aetherium/textures/gui/divinities/rewards/` — gift, ac_coins, consumable, weapon, blessing, curse (provisionales)
- `assets/aetherium/font/divinities.json` — un glifo privado por icono (U+E000 + orden del enum `Icon`)

Para ajustar la altura del icono en pantalla cambia `ascent` (y `height`) en `divinities.json`.

## Ficha de divinidad y avisos
`assets/aetherium/textures/gui/divinities/card/background.png`, los retratos y `assets/aetherium/font/divinity_card.json` se generan con `python3 tools/make_card_assets.py`. Los modelos `card_blank` y `card_dim` (objetos invisibles y botón oscurecido) están en `assets/aetherium/items`, `models/item` y `textures/item`.

También se generan `notice.png` (fondo de los avisos), `dialog_font.png` (fuente de ancho fijo para el texto de los cuadros) y las fuentes `dialog_t` y `dialog_0` a `dialog_6` (una por línea de texto).
