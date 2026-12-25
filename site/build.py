"""여행 데이터로 문서·지도·웹 페이지를 만듭니다.

입력 (직접 고치는 파일)
  countries/<나라>/country.json          나라 공통 정보
  countries/<나라>/cities/<도시>/city.json 도시 정보와 장소 목록 (단일 원본)
출력 (자동 생성, 직접 고치지 않음)
  countries/<나라>/cities/<도시>/README.md 도시 문서
  countries/<나라>/cities/<도시>/<도시>.kml 구글 '내 지도' 가져오기용
  site/index.html                         휴대폰용 웹 페이지 (PC에서 바로 열기용)
  docs/index.html                         같은 페이지 (GitHub Pages용)
  data/index.json, data/cities/*.json     앱(APK)이 GitHub에서 읽어 가는 데이터

실행: python3 site/build.py
"""
import datetime, hashlib, html, json, pathlib, re, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
IMG = ROOT / "data/img"  # 장소 사진 (앱과 웹이 같이 씀)
IMG_URL = "https://raw.githubusercontent.com/hwet-j/my_travel_info/HEAD/data/img/"
REPO_URL = "https://github.com/hwet-j/my_travel_info/blob/HEAD"  # HEAD = 저장소 기본 브랜치
CATS = {"s": "관광", "f": "맛집", "h": "온천", "p": "쇼핑", "c": "치이카와", "d": "근교"}
LEVELS = {"official": "공식", "tourism": "공식 관광 사이트", "media": "여행·맛집 매체", "none": "미확인"}
SEASONS = {"spring": "봄", "summer": "여름", "autumn": "가을", "winter": "겨울"}
REQUIRED = ["id", "cat", "name", "q", "area", "go", "stay", "pro", "con", "level"]
KML_COLOR = {"s": "ffc55724", "f": "ff0b57d4", "h": "ff788a0b", "p": "ffc04274", "c": "ff6f33d4", "d": "ff75645a"}


def load():
    countries, errors = [], []
    for cfile in sorted(ROOT.glob("countries/*/country.json")):
        country = json.loads(cfile.read_text())
        country["dir"] = cfile.parent
        country["cities"] = []
        for f in sorted(cfile.parent.glob("cities/*/city.json")):
            city = json.loads(f.read_text())
            for p in city["places"]:
                if p.get("spend"): p["price"] = " · ".join(x for x in [spend_text(p["spend"]), p.get("price")] if x)
            city["dir"] = f.parent
            ids = set()
            for p in city["places"]:
                miss = [k for k in REQUIRED if not p.get(k)]
                if miss: errors.append(f"{city['id']} {p.get('id')}: 빠진 값 {miss}")
                if p["id"] in ids: errors.append(f"{city['id']}: 코드 중복 {p['id']}")
                if p["cat"] not in CATS: errors.append(f"{city['id']} {p['id']}: 모르는 분류 {p['cat']}")
                if p.get("season") and p["season"] not in SEASONS: errors.append(f"{p['id']}: 모르는 계절 {p['season']}")
                g = p.get("img")
                if g and (not re.fullmatch(r"[A-Za-z0-9_-]+\.jpg", g.get("f", "")) or not (IMG / g["f"]).exists()): errors.append(f"{city['id']} {p['id']}: 사진 파일 없음 {g.get('f')}")
                if g and not (g.get("by") and g.get("lic") and g.get("url")): errors.append(f"{city['id']} {p['id']}: 사진 출처(by, lic, url) 없음")
                ids.add(p["id"])
            dids = {x["id"] for x in city.get("districts", [])}
            for p in city["places"]:
                if dids and p.get("district") not in dids: errors.append(f"{city['id']} {p['id']}: 모르는 지역 {p.get('district')}")
            for it in city.get("itineraries", []):
                for di, day in enumerate(it["days"]):
                    for st in day["stops"]:
                        if st[1] and st[1] not in ids: errors.append(f"{city['id']} 일정 '{it['title']}' {di+1}일차: 없는 코드 {st[1]}")
            for r in city.get("routes", []):
                bad = [s for s in r["stops"] if s not in ids]
                if bad: errors.append(f"{city['id']} 동선 '{r['name']}': 없는 코드 {bad}")
            city["trips"] = [t for t in sorted(cfile.parent.glob("trips/*/README.md")) if f"cities/{city['id']}/" in t.read_text()]
            country["cities"].append(city)
        order = country.get("cityOrder", [])
        country["cities"].sort(key=lambda c: order.index(c["id"]) if c["id"] in order else len(order))
        countries.append(country)
    if errors:
        sys.exit("데이터 오류:\n" + "\n".join(errors))
    return countries


def cell(s):
    return (s or "").replace("|", "\\|").replace("\n", " ")


def city_readme(country, city):
    rel = lambda p: "../../" + p.relative_to(country["dir"]).as_posix()
    L = [f"# {city['name']} ({city.get('nameLocal', '')})", "",
         "> 이 문서는 `city.json`에서 자동으로 만들어집니다. 내용을 바꾸려면 `city.json`을 고친 뒤 `python3 site/build.py`를 실행하세요.", "",
         city.get("summary", ""), "",
         f"- 나라 공통 정보: [{country['name']}](../../README.md)"]
    for s in city.get("seasons", {}):
        L.append(f"- 계절: [{country['name']} {SEASONS[s]}](../../seasons/{s}.md)")
    for t in city["trips"]:
        L.append(f"- 여행: [{t.parent.name}]({rel(t)})")
    L += [f"- 구글 '내 지도' 가져오기용: [{city['id']}.kml]({city['id']}.kml)", "",
          f"**기준점**: {city['base']['label']} ({city['base'].get('note', '')}). 이동 시간은 여기서부터입니다.", "",
          "**확인 표시**: " + " / ".join(f"{v}" for v in LEVELS.values()) + ". 영업시간·요금은 확인한 날짜 기준이며 바뀔 수 있습니다. 좋은 점·아쉬운 점은 평판과 확인한 사실을 바탕으로 정리한 의견입니다.", "",
          "## 기본 정보", "", "| 항목 | 내용 |", "|---|---|"]
    L += [f"| {cell(k)} | {cell(v)} |" for k, v in city.get("info", [])]
    for s, rows in city.get("seasons", {}).items():
        L += ["", f"## {SEASONS[s]}", "", "| 항목 | 내용 |", "|---|---|"] + [f"| {cell(k)} | {cell(v)} |" for k, v in rows]
        sp = [p for p in city["places"] if p.get("season") == s]
        if sp:
            L += ["", f"{SEASONS[s]} 한정: " + ", ".join(f"{p['id']} {p['name']} ({p.get('period', '')})" for p in sp)]
    if city.get("budget"):
        L += ["", f"## {city['budget']['title']}", "", "| 항목 | 금액 |", "|---|---|"] + [f"| {cell(k)} | {cell(v)} |" for k, v in city["budget"]["rows"]]
    for cat, cname in CATS.items():
        ps = [p for p in city["places"] if p["cat"] == cat]
        if not ps: continue
        L += ["", f"## {cname}", "", "| 코드 | 장소 | 위치 | 이동 | 머무는 시간 | 영업시간 · 휴무 · 요금 | 좋은 점 | 아쉬운 점 | 확인 |", "|---|---|---|---|---|---|---|---|---|"]
        for p in ps:
            biz = " · ".join(x for x in [p.get("hours"), ("휴무 " + p["closed"]) if p.get("closed") else "", p.get("price")] if x) or "-"
            name = f"[{p['name']}](https://www.google.com/maps/search/?api=1&query={html.escape(p['q']).replace(' ', '+')})"
            if p.get("note"): name += f"<br>{p['note']}"
            if p.get("station"): name += f"<br>🚉 {p['station']}"
            if p.get("items"): name += "<br>" + ", ".join(a + (f" {b}" if b else "") for a, b in p["items"])
            if p.get("tip"): name += f"<br>팁: {p['tip']}"
            if p.get("phone"): name += f"<br>☎ {p['phone']}"
            chk = LEVELS[p["level"]] + (f" {p['checked']}" if p.get("checked") else "")
            if p.get("src"): chk += "<br>" + ", ".join(f"[{a}]({b})" for a, b in p["src"])
            L.append(f"| {p['id']} | {cell(name)} | {cell(p['area'])} | {cell(p['go'])} | {cell(p['stay'])} | {cell(biz)} | {cell(p['pro'])} | {cell(p['con'])} | {cell(chk)} |")
    if city.get("routes"):
        L += ["", "## 같이 묶기 좋은 동선", "", "| 묶음 | 순서 | 시간 |", "|---|---|---|"]
        L += [f"| {r['name']} | {' → '.join(r['stops'])} | {r['time']} |" for r in city["routes"]]
    return "\n".join(L) + "\n"


def kml(city):
    e = html.escape
    styles = "".join(f'<Style id="{k}"><IconStyle><color>{v}</color><Icon><href>https://maps.google.com/mapfiles/kml/paddle/wht-blank.png</href></Icon></IconStyle></Style>' for k, v in KML_COLOR.items())
    folders = ""
    for k, n in CATS.items():
        ps = [p for p in city["places"] if p["cat"] == k and p.get("lat") is not None]
        if not ps: continue
        pm = ""
        for p in ps:
            desc = "\n".join(x for x in [f"{p['area']} · {p['go']} · 머무는 시간 {p['stay']}", p.get("note"), p.get("hours") and "영업 " + p["hours"], p.get("closed") and "휴무 " + p["closed"], p.get("price") and "요금 " + p["price"], "좋은 점: " + p["pro"], "아쉬운 점: " + p["con"], "구글맵 검색어: " + p["q"]] if x)
            pm += f'<Placemark><name>{e(p["id"] + " " + p["name"])}</name><styleUrl>#{k}</styleUrl><description>{e(desc)}</description><Point><coordinates>{p["lng"]},{p["lat"]},0</coordinates></Point></Placemark>'
        folders += f"<Folder><name>{n}</name>{pm}</Folder>"
    return f'<?xml version="1.0" encoding="UTF-8"?>\n<kml xmlns="http://www.opengis.net/kml/2.2"><Document><name>{e(city["name"])}</name>{styles}{folders}</Document></kml>\n'


def site_data(countries):
    out = {"seasons": SEASONS, "levels": LEVELS, "countries": []}
    for c in countries:
        cities = []
        for city in c["cities"]:
            d = {k: v for k, v in city.items() if k not in ("dir", "trips")}
            d["kml"] = f"{REPO_URL}/{(city['dir'] / (city['id'] + '.kml')).relative_to(ROOT).as_posix()}"
            cities.append(d)
        out["countries"].append({"id": c["id"], "name": c["name"], "info": c.get("info", []), "seasons": c.get("seasons", {}), "booking": c.get("booking", []), "cities": cities})
    return out


def trip_summary(readme):
    text = readme.read_text()
    title = next((l[2:].strip() for l in text.splitlines() if l.startswith("# ")), readme.parent.name)
    status = re.search(r"^\| 상태 \| (.+?) \|", text, re.M)
    return {"id": readme.parent.name, "title": title, "status": status.group(1).strip() if status else "",
            "url": f"{REPO_URL}/{readme.relative_to(ROOT).as_posix()}"}


COMPANY = {"Osaka Metro": "오사카 메트로", "JR": "JR", "阪急電鉄": "한큐", "阪神電気鉄道": "한신", "近畿日本鉄道": "긴테쓰", "南海電気鉄道": "난카이",
           "京阪電気鉄道": "게이한", "阪堺電気軌道": "한카이 노면전차", "大阪モノレール": "오사카 모노레일", "神戸電鉄": "고베전철", "山陽電気鉄道": "산요전철",
           "神戸市交通局": "고베 지하철", "京都市交通局": "교토 지하철", "福岡市交通局": "후쿠오카 지하철", "西日本鉄道": "니시테쓰"}


BASIS = {"official": "공식 가격", "media": "매체 기준", "guess": "어림"}


def spend_text(s):
    """1인 금액. any 또는 lunch/dinner = [최소, 최대] 엔"""
    def r(v):
        a, b = v
        return f"{b:,}엔 이하" if a == 0 else f"약 {a:,}엔" if a == b else f"약 {a:,}~{b:,}엔"
    t = r(s["any"]) if "any" in s else f"점심 {r(s['lunch'])}, 저녁 {r(s['dinner'])}"
    return f"1인 {t} (" + " · ".join(x for x in [s.get("of"), BASIS[s["basis"]]] if x) + ")"


def moves(city, holidays):
    """build_moves.py 가 계산한 이동 시간. 역 이름을 한글로 바꿔 앱 데이터에 넣는다"""
    f = city["dir"] / "moves.json"
    if not f.exists(): return None
    m = json.loads(f.read_text())
    ko = json.loads((ROOT / "site/stations_ko.json").read_text())
    tr = json.loads((city["dir"] / "transit.json").read_text())
    ko = {**ko, **{k: v[0] for k, v in tr["stops"].items()}}
    ja = lambda n: n if n in tr["stops"] else n.split("(")[0]
    lost = [p["id"] for p in city["places"] if p.get("lat") and p["id"] not in m["ids"]]
    if lost: print(f"! {city['name']}: 이동 시간이 없는 장소 {lost} → site/build_moves.py 를 다시 실행하세요")
    # 경로 = 구간들을 '>'로, 구간 = 타는역|한자|내리는역|한자|회사|종류(1 특급권, 2 신칸센, 3 버스, 4 예약 고속버스, 5 배)
    paths = [">".join("|".join([ko.get(ja(a), ja(a)), ja(a), ko.get(ja(b), ja(b)), ja(b), COMPANY.get(g, g), str(e) if e else ""]) for a, b, g, e in p) for p in m["paths"]]
    return {"day": m["day"], "ids": m["ids"], "far": m["far"], "paths": paths, "rows": m["rows"],
            "taxi": tr["taxi"], "holidays": holidays,
            "lines": {f"{l['company']} {l['name']}": {k: l[k] for k in ("fare", "note", "src", "checked") if k in l} for l in tr["lines"]}}


def app_data(countries):
    """앱(APK)이 GitHub에서 읽는 데이터: data/index.json + data/cities/<나라>-<도시>.json"""
    out = ROOT / "data"; (out / "cities").mkdir(parents=True, exist_ok=True)
    index = {"schema": 1, "seasons": SEASONS, "levels": LEVELS, "categories": CATS, "countries": []}
    files = {}
    for c in countries:
        ce = {"id": c["id"], "name": c["name"], "currency": c.get("currency", ""), "info": c.get("info", []),
              "seasons": c.get("seasons", {}), "booking": c.get("booking", []), "cities": [],
              "emergency": c.get("emergency", []), "checklist": c.get("checklist", []),
              "trips": [trip_summary(t) for t in sorted(c["dir"].glob("trips/*/README.md"))]}
        for city in c["cities"]:
            d = {k: v for k, v in city.items() if k not in ("dir", "trips")}
            d["kml"] = f"{REPO_URL}/{(city['dir'] / (city['id'] + '.kml')).relative_to(ROOT).as_posix()}"
            d["moves"] = moves(city, c.get("holidays", {}).get("days", []))
            name = f"cities/{c['id']}-{city['id']}.json"
            files[name] = json.dumps(d, ensure_ascii=False, indent=1) + "\n"
            ce["cities"].append({"id": city["id"], "name": city["name"], "nameLocal": city.get("nameLocal", ""),
                                 "color": city.get("color", ""), "summary": city.get("summary", ""),
                                 "placeCount": len(city["places"]), "file": name})
        index["countries"].append(ce)
    body = json.dumps(index, ensure_ascii=False, sort_keys=True) + "".join(files[k] for k in sorted(files))
    version = hashlib.sha1(body.encode()).hexdigest()[:12]
    old = out / "index.json"
    prev = json.loads(old.read_text()) if old.exists() else {}
    index["version"] = version
    index["updatedAt"] = prev.get("updatedAt") if prev.get("version") == version else datetime.datetime.now(datetime.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    for f in (out / "cities").glob("*.json"):
        if f"cities/{f.name}" not in files: f.unlink()
    for name, text in files.items(): (out / name).write_text(text)
    old.write_text(json.dumps(index, ensure_ascii=False, indent=1) + "\n")
    return version


def main():
    countries = load()
    for c in countries:
        for city in c["cities"]:
            (city["dir"] / "README.md").write_text(city_readme(c, city))
            (city["dir"] / f"{city['id']}.kml").write_text(kml(city))
    tpl = (ROOT / "site/template.html").read_text()
    page = tpl.replace("/*DATA*/", json.dumps(site_data(countries), ensure_ascii=False))
    # GitHub Pages용: <html>/<head> 뼈대를 붙여 docs/index.html 로 저장
    docs = ROOT / "docs"; docs.mkdir(exist_ok=True)
    head, body = page.split("<style>", 1)
    full = ('<!doctype html>\n<html lang="ko">\n<head>\n<meta charset="utf-8">\n<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">\n' + head + "<style>" + body.split("</style>", 1)[0] + "</style>\n</head>\n<body>\n" + body.split("</style>", 1)[1] + "</body>\n</html>\n")
    (docs / "index.html").write_text(full.replace("/*IMG*/", IMG_URL))
    (ROOT / "site/index.html").write_text(full.replace("/*IMG*/", "../data/img/"))
    # claude.ai 아티팩트는 외부 사진을 못 불러와서 사진을 넣은 파일 하나로 만듦: python3 site/build.py --artifact <저장할 파일>
    if "--artifact" in sys.argv:
        import base64
        imgs = {f.name: "data:image/jpeg;base64," + base64.b64encode(f.read_bytes()).decode() for f in sorted(IMG.glob("*.jpg"))}
        pathlib.Path(sys.argv[sys.argv.index("--artifact") + 1]).write_text(
            full.replace('const IMG="/*IMG*/";', "const IMGS=" + json.dumps(imgs) + ";").replace("${IMG}${g.f}", "${IMGS[g.f]}"))
    (docs / ".nojekyll").write_text("")
    print("data version", app_data(countries))
    for c in countries:
        print(c["name"], {city["name"]: len(city["places"]) for city in c["cities"]})


if __name__ == "__main__":
    main()
