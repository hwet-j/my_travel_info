"""places.py 데이터로 web/index.html 과 maps/*.kml 을 만듭니다.  실행: python3 web/build.py"""
import json, pathlib, html, importlib.util
here = pathlib.Path(__file__).parent
spec = importlib.util.spec_from_file_location("places", here / "places.py"); P = importlib.util.module_from_spec(spec); spec.loader.exec_module(P)
KEYS = "id cat name q area go stay when note pro con lat lng".split()
def rows(lst): return [dict(zip(KEYS, r)) for r in lst]
data = {c: {"places": rows(getattr(P, c.upper())), "routes": [{"name": n, "time": t, "stops": s} for n, t, s in P.ROUTES[c]]} for c in ("osaka", "fukuoka")}
for c in data:
    ids = {p["id"] for p in data[c]["places"]}
    assert len(ids) == len(data[c]["places"]), c
    for r in data[c]["routes"]: assert set(r["stops"]) <= ids, r
tpl = (here / "template.html").read_text()
(here / "index.html").write_text(tpl.replace("/*DATA*/", json.dumps(data, ensure_ascii=False)))
CATN = {"s": "관광", "f": "맛집", "h": "온천", "p": "쇼핑", "c": "치이카와", "d": "근교"}
COL = {"s": "ffc55724", "f": "ff0b57d4", "h": "ff788a0b", "p": "ffc04274", "c": "ff6f33d4", "d": "ff75645a"}
out = here.parent / "maps"; out.mkdir(exist_ok=True)
for c, title in (("osaka", "오사카 겨울 여행"), ("fukuoka", "후쿠오카 겨울 여행")):
    e = html.escape
    styles = "".join(f'<Style id="{k}"><IconStyle><color>{v}</color><Icon><href>https://maps.google.com/mapfiles/kml/paddle/wht-blank.png</href></Icon></IconStyle></Style>' for k, v in COL.items())
    folders = ""
    for k, n in CATN.items():
        ps = [p for p in data[c]["places"] if p["cat"] == k and p["lat"] is not None]
        if not ps: continue
        pm = "".join(
            f'<Placemark><name>{e(p["id"]+" "+p["name"])}</name><styleUrl>#{k}</styleUrl>'
            f'<description>{e(p["area"]+" · "+p["go"]+" · 머무는 시간 "+p["stay"]+chr(10)+p["note"]+chr(10)+"좋은 점: "+p["pro"]+chr(10)+"아쉬운 점: "+p["con"]+chr(10)+"구글맵 검색어: "+p["q"])}</description>'
            f'<Point><coordinates>{p["lng"]},{p["lat"]},0</coordinates></Point></Placemark>' for p in ps)
        folders += f"<Folder><name>{n}</name>{pm}</Folder>"
    (out / f"{c}.kml").write_text(f'<?xml version="1.0" encoding="UTF-8"?>\n<kml xmlns="http://www.opengis.net/kml/2.2"><Document><name>{title}</name>{styles}{folders}</Document></kml>\n')
print({c: len(d["places"]) for c, d in data.items()})
