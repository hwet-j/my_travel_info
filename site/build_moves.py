#!/usr/bin/env python3
"""장소 사이 실제 이동 시간을 미리 계산해 도시 폴더의 moves.json 으로 저장한다.

  python3 site/build_moves.py <철도 GTFS zip> [도시 id ...]
  python3 site/build.py   # 앱 데이터(data/)에 합침

- 걷기: OpenStreetMap 보행로 (routing.openstreetmap.de, FOSSGIS의 OSRM). 이용 규칙대로 1초에 한 번 이하로 묻는다.
- 전철: 철도 시간표(GTFS)에서 평일 낮 10시대 출발 여섯 번을 찾아 가운데 값을 쓴다.
  시간표 받는 곳: https://api.transitous.org/gtfs/jp_japan-rail.gtfs.zip (약 47MB, 저장소에 넣지 않음)
- 역이 2km 안에 없는 곳은 가까운 역에서 버스·택시로 잇는다 (moves.json 의 far)
- 택시: OpenStreetMap 도로 (막히지 않을 때). 버스 시간표는 공개 자료가 없어 넣지 않았다.
장소를 추가하거나 좌표를 고쳤을 때 다시 실행한다.
"""
import csv, datetime, io, json, math, multiprocessing, pathlib, statistics, subprocess, sys, time, zipfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
UA = "OfflineTravelTimes/1.0 (non-commercial)"
ENTER, EXIT, CHANGE = 180, 120, 240  # 승강장까지, 출구까지, 같은 역에서 갈아타기 (초)
REACH = 2200                         # 역까지 걸어가 볼 거리 (m, 직선)
DEPARTS = [36000 + 600 * i for i in range(6)]
HORIZON = 5 * 3600
EXPRESS = "103"                       # 특급
PAID = {"JR", "近畿日本鉄道", "南海電気鉄道"}  # 특급권 요금이 따로 드는 회사. 한큐·니시테쓰 등은 무료
LONG_DEPARTS = [27000 + 1800 * i for i in range(14)]  # 먼 곳은 7:30~14:00 출발을 모두 보고 기다림을 뺀 가장 빠른 편


def dist(a, b):
    r = math.pi / 180
    h = math.sin((b[0] - a[0]) * r / 2) ** 2 + math.cos(a[0] * r) * math.cos(b[0] * r) * math.sin((b[1] - a[1]) * r / 2) ** 2
    return 12742000 * math.asin(math.sqrt(h))


def table(kind, pts, src=None, dst=None):
    """OSRM 이동 시간(초)·거리(m) 표"""
    prof = "driving" if kind == "car" else "foot"
    url = f"https://routing.openstreetmap.de/routed-{kind}/table/v1/{prof}/" + ";".join(f"{p[1]},{p[0]}" for p in pts) + "?annotations=duration,distance"
    if src is not None:
        url += "&sources=" + ";".join(map(str, src)) + "&destinations=" + ";".join(map(str, dst))
    for wait in (1.2, 5, 15, 30):
        time.sleep(wait)
        r = subprocess.run(["curl", "-s", "-m", "60", "-A", UA, url], capture_output=True, text=True).stdout
        try:
            j = json.loads(r)
            if j["code"] == "Ok":
                return j["durations"], j["distances"]
        except (ValueError, KeyError):
            pass
    sys.exit("경로 서버 오류: " + r[:200])


def load_rail(path, box, day):
    z = zipfile.ZipFile(path)
    rows = lambda n: csv.reader(io.TextIOWrapper(z.open(n), "utf-8-sig"))
    def cols(it, *names):
        h = next(it); return [h.index(n) for n in names]
    it = rows("stops.txt"); a, b, c, d = cols(it, "stop_id", "stop_name", "stop_lat", "stop_lon")
    stops = {}
    for r in it:
        la, lo = float(r[c]), float(r[d])
        if box[0] <= la <= box[1] and box[2] <= lo <= box[3]:
            stops[r[a]] = (la, lo, r[b])
    it = rows("calendar_dates.txt"); a, b, c = cols(it, "service_id", "exception_type", "date")
    active = {r[a] for r in it if r[c] == day and r[b] == "1"}
    it = rows("routes.txt"); a, b, c = cols(it, "route_id", "agency_id", "route_type")
    routes = {r[a]: (r[b], r[c]) for r in it}
    it = rows("trips.txt"); a, b, c = cols(it, "route_id", "service_id", "trip_id")
    trips = {r[c]: routes[r[a]] for r in it if r[b] in active and routes[r[a]][1] != "101"}  # 신칸센은 뺌 (요금이 크게 다름)
    it = rows("stop_times.txt"); a, b, c, d = cols(it, "trip_id", "arrival_time", "departure_time", "stop_id")
    sec = lambda t: int(t[:-6]) * 3600 + int(t[-5:-3]) * 60 + int(t[-2:])
    con, prev = [], None
    for r in it:
        if r[a] not in trips: prev = None; continue
        ok = r[d] in stops
        if prev and prev[0] == r[a] and ok:
            dep, arr = prev[2], sec(r[b])
            if LONG_DEPARTS[0] <= dep <= LONG_DEPARTS[-1] + HORIZON: con.append((dep, arr, prev[1], r[d], r[a]))
        prev = (r[a], r[d], sec(r[c])) if ok else None
    con.sort()
    used = {c[2] for c in con} | {c[3] for c in con}
    return {k: v for k, v in stops.items() if k in used}, con, trips


def scan(args):
    """한 장소에서 모든 장소까지. 결과: {장소: [(걸린 초, 구간들)]}"""
    origin, access, egress, foot, con, trips, departs = args
    long, out = len(departs) > 6, {}
    walk_to = dict(access)
    for t0 in departs:
        best, via, on = {}, {}, {}
        for s, w in access: best[s] = t0 + w + ENTER; via[s] = None
        for i, (dep, arr, u, v, trip) in enumerate(con):
            if dep < t0: continue
            if dep > t0 + HORIZON: break
            if trip not in on:
                if best.get(u, 1 << 30) > dep: continue
                on[trip] = (u, dep)
            # best 는 '탈 수 있는 시각'(갈아타는 시간 포함)
            if arr + CHANGE < best.get(v, 1 << 30):
                best[v] = arr + CHANGE; via[v] = (trip, on[trip][0], v, on[trip][1], arr)
                for x, w in foot.get(v, ()):
                    if arr + w + CHANGE < best.get(x, 1 << 30):
                        best[x] = arr + w + CHANGE; via[x] = (trip, on[trip][0], v, on[trip][1], arr)
        for place, stops in egress.items():
            if place == origin: continue
            cand = [(via[s][4] + (0 if via[s][2] == s else 1 << 20) + EXIT + w, s) for s, w in stops if via.get(s)]
            if not cand: continue
            end, s = min(cand)
            if end >= 1 << 20: continue
            legs, cur = [], via[s]
            while cur and len(legs) < 8:
                legs.append((cur[1], cur[2], trips[cur[0]][0], trips[cur[0]][1])); cur = via.get(cur[1])
            legs.reverse()
            start = t0
            if long:  # 첫 열차에 맞춰 나선다고 봄
                first = via[s]
                while via.get(first[1]): first = via[first[1]]
                start = first[3] - ENTER - walk_to.get(first[1], 0)
            out.setdefault(place, []).append((end - start, tuple(legs)))
    return origin, out


def run(city, gtfs):
    d = next(ROOT.glob(f"countries/*/cities/{city}"))
    places = [p for p in json.loads((d / "city.json").read_text())["places"] if p.get("lat")]
    pts = [(p["lat"], p["lng"]) for p in places]
    n = len(pts)
    assert n <= 100, "한 번에 100곳까지 (경로 서버 제한). 나눠 묻도록 고쳐야 함"
    m = 0.12
    box = (min(p[0] for p in pts) - m, max(p[0] for p in pts) + m, min(p[1] for p in pts) - m, max(p[1] for p in pts) + m)
    day = datetime.date.today() + datetime.timedelta(days=14)
    while day.weekday() != 3: day += datetime.timedelta(days=1)  # 목요일
    stops, con, trips = load_rail(gtfs, box, day.strftime("%Y%m%d"))
    print(city, "장소", n, "역", len(stops), "운행 구간", len(con), "기준일", day)

    walk, meters = table("foot", pts)
    car, _ = table("car", pts)
    near = [s for s, v in stops.items() if any(dist(v, p) < REACH for p in pts)]
    access = [[] for _ in pts]
    for k in range(0, len(near), 100):
        part = near[k:k + 100]
        t, _ = table("foot", pts + [stops[s][:2] for s in part], range(n), range(n, n + len(part)))
        for i in range(n):
            access[i] += [(s, round(t[i][j])) for j, s in enumerate(part) if t[i][j] is not None and dist(stops[s], pts[i]) < REACH and t[i][j] < 2400]
    # 걸어갈 역이 없는 곳은 가까운 역에서 버스·택시 (기다리는 시간 10분)
    far_ids = [i for i in range(n) if not access[i]]
    for i in far_ids:
        c = sorted((s for s in stops if dist(stops[s], pts[i]) < 12000), key=lambda s: dist(stops[s], pts[i]))[:8]
        if c:
            t, _ = table("car", [pts[i]] + [stops[s][:2] for s in c])
            access[i] = [(s, round(t[0][k + 1]) + 600) for k, s in enumerate(c) if t[0][k + 1] is not None and t[0][k + 1] < 1500]
    # 걸어서 갈아탈 만한 역끼리 묶음
    ids = list(stops); foot, seen, batch, groups = {}, set(), [], []
    link = {a: [b for b in ids if b != a and dist(stops[a], stops[b]) < 500] for a in ids}
    for a in ids:
        if a in seen or not link[a]: continue
        g, todo = [], [a]; seen.add(a)
        while todo:
            x = todo.pop(); g.append(x)
            for y in link[x]:
                if y not in seen: seen.add(y); todo.append(y)
        if len(batch) + len(g) > 100: groups.append(batch); batch = []
        batch += g
    if batch: groups.append(batch)
    for g in groups:
        t, _ = table("foot", [stops[s][:2] for s in g])
        at = {s: i for i, s in enumerate(g)}
        for a in g: foot[a] = [(b, round(t[at[a]][at[b]])) for b in link[a] if t[at[a]][at[b]] is not None]

    egress = {i: access[i] for i in range(n)}
    paid = lambda t: t[1] == EXPRESS and t[0] in PAID
    local = [c for c in con if not paid(trips[c[4]]) and c[0] >= DEPARTS[0]]
    with multiprocessing.Pool() as pool:
        rail = dict(pool.map(scan, [(i, access[i], egress, foot, local, trips, DEPARTS) for i in range(n)], chunksize=2))
        # 일반 열차로 1시간 30분 넘게 걸리거나 못 가는 곳만 특급까지 찾는다
        far = lambda i: [j for j in range(n) if j != i and access[j] and (len(rail[i].get(j, [])) < 4 or sorted(rail[i][j])[len(rail[i][j]) // 2][0] > 5400)]
        todo = {i: far(i) for i in range(n) if access[i]}
        for i, found in pool.imap(scan, [(i, access[i], {j: access[j] for j in v}, foot, con, trips, LONG_DEPARTS) for i, v in todo.items() if v]):
            rail[i].update({j: [min(x)] for j, x in found.items()})

    used, paths, path_at, rows = {}, [], {}, []
    minutes = lambda s: None if s is None else max(1, round(s / 60))
    for i in range(n):
        row = []
        for j in range(n):
            w, c, r, pid = minutes(walk[i][j]), minutes(car[i][j]), None, None
            found = rail[i].get(j, [])
            if i != j and (len(found) >= 4 or len(found) == 1):
                found = sorted(found); sec_, legs = found[len(found) // 2]
                r = minutes(sec_)
                if w is not None and w <= r: r = None  # 걷는 게 빠르면 전철은 필요 없음
                else:
                    key = tuple((stops[a][2], stops[b][2], ag, paid((ag, ty))) for a, b, ag, ty in legs)
                    for a, b, *_ in key: used[a] = used.get(a, 0) + 1; used[b] = used.get(b, 0) + 1
                    if key not in path_at: path_at[key] = len(paths); paths.append(key)
                    pid = path_at[key]
            row.append([w, None if meters[i][j] is None else round(meters[i][j]), c, r, pid])
        rows.append(row)
    return d, day, [p["id"] for p in places], rows, paths, used, [places[i]["id"] for i in far_ids if access[i]]


def main():
    gtfs, cities = sys.argv[1], sys.argv[2:] or ["osaka", "fukuoka"]
    for c in cities:
        d, day, ids, rows, paths, used, far = run(c, gtfs)
        # 한 쌍 = "걷는 분,거리 m,택시 분,전철 분,경로 번호" (없으면 빈칸)
        enc = [";".join(",".join("" if v is None else str(v) for v in x) for x in row) for row in rows]
        out = {"day": str(day), "ids": ids, "far": far, "paths": [[list(l) for l in p] for p in paths], "rows": enc}
        ko = json.loads((ROOT / "site/stations_ko.json").read_text())
        print("한글 이름 없는 역:", " ".join(sorted(x for x in used if x.split("(")[0] not in ko)))
        (d / "moves.json").write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")) + "\n")
        print(c, "경로", len(paths), "역 이름", len(used), (d / "moves.json").stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
