"""Builds showcase pages for the README out of design/preview.html (same renderer, same artwork).

    python tools/make_showcase.py           -> design/showcase_<variant>.html for every variant
Then screenshot them (see README) into docs/.
"""
import json
from pathlib import Path

PROJECT = Path(__file__).resolve().parent.parent
PREVIEW = PROJECT / "design" / "preview.html"

# widget presets: shape + round options + charge
W = dict(
    sq_comb=dict(shape="square", l=92, r=90, caption="Квадрат · заряд однаковий"),
    sq_sep=dict(shape="square", l=84, r=41, caption="Квадрат · різний заряд"),
    sq_one=dict(shape="square", l=73, r=0, ron=False, caption="Квадрат · один навушник"),
    rd_big=dict(shape="round", rsize="big", rnum="single", l=88, r=86, caption="Круг · великі, один відсоток"),
    rd_pink=dict(shape="round", rsize="big", rnum="none", rcolor="#F2A9E8", l=76, r=38, caption="Круг · рожевий, без цифр"),
    rd_small=dict(shape="round", rsize="small", rnum="each", l=64, r=52, caption="Круг · маленькі, під кожним"),
    rd_lav=dict(shape="round", rsize="big", rnum="none", rcolor="#C9B6F2", l=55, r=55, caption="Круг · лавандовий"),
    idle=dict(shape="square", lon=False, ron=False, caption="Навушники не підключені"),
    rd_idle=dict(shape="round", lon=False, ron=False, caption="Навушники не підключені"),
    # README banner: outline buds on the squares, a solid big logo on the idle circle
    sq_comb_o=dict(shape="square", bud="outline", l=92, r=90, caption="Однаковий заряд · одна орбіта"),
    sq_sep_o=dict(shape="square", bud="outline", l=84, r=41, caption="Різний заряд · окремі орбіти"),
    rd_logo=dict(shape="round", lon=False, ron=False, plainLogo=True, big=100, caption="Навушники не підключені"),
)

CSS = """
body > *:not(#show):not(svg) { display: none !important; }
body { background: #00ff00; margin: 0; }
#show { font-family: "Segoe UI Variable Display", "Segoe UI", system-ui, sans-serif; color: #f4eaf2; }
#show .cap { font-size: 13px; color: #f6e9f3; opacity: .9; margin-top: 12px; text-align: center; text-shadow: 0 1px 4px #0009; }
#show .w > div:first-child { filter: drop-shadow(0 10px 22px rgba(20,8,24,.45)); }
#show .w { display: flex; flex-direction: column; align-items: center; }
#show h1 { margin: 0; font-weight: 650; letter-spacing: -.5px; }
#show .sub { color: #cdb7c8; }
"""

VARIANTS = {
    # A: a wide strip, title on top, one row of widgets on the pink wallpaper
    "a": dict(width=1600, zoom=1.15, html="""
<div style="padding:44px 56px 50px;background:url(showcase_bg.webp) center/cover">
  <h1 style="font-size:38px">Huawei FreeBuds · battery widget</h1>
  <div class="sub" style="font-size:17px;margin-top:6px;color:#fbe7f6">Заряд кожного навушника на головному екрані Android · квадратна й кругла версії</div>
  <div style="display:flex;justify-content:space-between;margin-top:38px">{sq_comb_o}{sq_sep_o}{idle}{rd_big}{rd_pink}</div>
</div>"""),
    # B: text on the left, a 3x2 grid of widgets on the right
    "b": dict(width=1600, zoom=1.0, html="""
<div style="display:flex;align-items:center;gap:56px;padding:48px 56px;background:linear-gradient(135deg,#1a121c 0%,#2a1a2c 100%)">
  <div style="flex:0 0 430px">
    <h1 style="font-size:42px;line-height:1.1">Huawei FreeBuds<br>battery widget</h1>
    <div class="sub" style="font-size:17px;margin-top:14px;line-height:1.55">
      Точний заряд лівого й правого навушника.<br>
      Квадрат із зірочками на орбітах або круг,<br>де навушники самі заповнюються як шкала.<br>
      Колір, шрифт, фон і анімація налаштовуються.</div>
  </div>
  <div style="flex:1;border-radius:28px;padding:34px 30px 26px;background:radial-gradient(120% 100% at 15% 10%, #e3a0d6 0%, #b36fab 35%, #7a4280 70%, #4a2856 100%);
              display:grid;grid-template-columns:repeat(3,1fr);gap:26px 10px">{sq_comb}{sq_sep}{idle}{rd_big}{rd_pink}{rd_small}</div>
</div>"""),
    # C: no text, two clean rows (square / round) on a dark wallpaper
    "c": dict(width=1600, zoom=1.1, html="""
<div style="padding:40px 50px 44px;background:radial-gradient(100% 90% at 70% 0%, #3b3446 0%, #1b1720 60%, #0c0a0e 100%)">
  <div style="display:flex;justify-content:space-around">{sq_comb}{sq_sep}{sq_one}{idle}</div>
  <div style="display:flex;justify-content:space-around;margin-top:34px">{rd_big}{rd_pink}{rd_small}{rd_lav}</div>
</div>"""),
}

SCRIPT = """
const SHOW = __SHOW__;
const BASE = { l: 90, r: 90, lon: true, ron: true, shape: "square", rsize: "big", rnum: "single", rcolor: "#FFFFFF", twinkles: true,
               bud: "white", alpha: 200 };
const BIG_LOGO_SVG = D.svg.logoBig;
// banner: a dark smoked card (the app's dark background option) so the shapes stand out on the bright wallpaper
{ const d = D.svg.card.match(/d="([^"]+)"/)[1];
  D.svg.card = `<path d="${d}" fill="#1F1822"/><path d="${d}" fill="none" stroke="#fff" stroke-opacity="0.16" stroke-width="0.8"/>`; }
renderAll = function () {
  anims = [];
  state.zoom = __ZOOM__;
  for (const [id, p] of Object.entries(SHOW)) {
    const o = Object.assign({}, BASE, p);
    Object.assign(state, { shape: o.shape, rsize: o.rsize, rnum: o.rnum, rcolor: o.rcolor, twinkles: o.twinkles, bud: o.bud, alpha: o.alpha });
    D.svg.logoBig = o.plainLogo ? D.svg.logo : BIG_LOGO_SVG;   // plain pink logo instead of the glowing one
    state[id] = { l: o.l, r: o.r, lon: o.lon, ron: o.ron, big: o.big };
    render(id);
  }
  for (const a of anims) {
    const o = D.orbits[a.key];
    a.parts = o.stars.map((_, si) => ({
      fl: D.flicker[si % D.flicker.length],
      star: document.getElementById(`${a.id}s${si}`), k: document.getElementById(`${a.id}s${si}k`), g: document.getElementById(`${a.id}s${si}g`),
      path: document.getElementById(`${a.id}s${si}t0`),
      trails: D.trails.map(([f], ti) => ({ f, el: document.getElementById(`${a.id}s${si}t${ti}`) })),
    }));
    a.tw = o.twinkles.map((tw, i) => ({ tw, el: document.getElementById(`${a.id}tw${i}`) }));
  }
};
renderAll();
"""

def build(name, v):
    html = v["html"]
    used = {}
    for key, p in W.items():
        tag = "{" + key + "}"
        if tag in html:
            wid = f"s_{key}"
            used[wid] = p
            html = html.replace(tag, f'<div class="w"><div id="{wid}"></div><div class="cap">{p["caption"]}</div></div>')
    page = PREVIEW.read_text(encoding="utf-8")
    inject = (f'<style>{CSS}#show {{ width: {v["width"]}px; }}</style><div id="show">{html}</div>'
              f'<script>{SCRIPT.replace("__SHOW__", json.dumps(used)).replace("__ZOOM__", str(v["zoom"]))}</script>')
    out = PROJECT / "design" / f"showcase_{name}.html"
    out.write_text(page.replace("</body>", inject + "\n</body>"), encoding="utf-8")
    return out

if __name__ == "__main__":
    for n, v in VARIANTS.items():
        print(build(n, v))
