#!/usr/bin/env python3
"""장소 사이 실제 이동 시간을 미리 계산해 도시 폴더의 moves.json 으로 저장한다.

  python3 site/build_moves.py <철도 GTFS zip> [도시 id ...]
  python3 site/build.py   # 앱 데이터(data/)에 합침

- 걷기: OpenStreetMap 보행로 (routing.openstreetmap.de, FOSSGIS의 OSRM). 이용 규칙대로 1초에 한 번 이하로 묻는다.
- 대중교통: 철도 시간표(GTFS)와 도시 폴더의 transit.json(버스·고속버스·배, 운행사 공식 시간표)을 합쳐
  평일 낮 10시대 출발 여섯 번을 찾아 가운데 값을 쓴다. 일요일 값과 막차 시각도 구한다.
- 빠른 편(fast): 신칸센·특급·예약 고속버스를 타면 15분 넘게 줄어드는 곳
  시간표 받는 곳: https://api.transitous.org/gtfs/jp_japan-rail.gtfs.zip (약 47MB, 저장소에 넣지 않음)
- 역이 2km 안에 없는 곳은 가까운 역에서 버스·택시로 잇는다 (moves.json 의 far)
- 택시: OpenStreetMap 도로 시간에 시내 구간 정체를 더함. 속도는 국토교통성 2021년도 도로교통센서스의
  시내 일반도로 낮 12시간 평균(transit.json 의 taxi.kmh). 요금은 거리와 공식 요금표로 앱이 계산한다.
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
SHINKANSEN, COACH = "101", "coach"
PAID = {"JR", "近畿日本鉄道", "南海電気鉄道"}  # 특급권 요금이 따로 드는 회사. 한큐·니시테쓰 등은 무료
FLAGS = {SHINKANSEN: 2, "bus": 3, COACH: 4, "ship": 5}
LONG_DEPARTS = [27000 + 1800 * i for i in range(14)]  # 먼 곳은 7:30~14:00 출발을 모두 보고 기다림을 뺀 가장 빠른 편


def FLAG(agency, kind):
    """0 전철, 1 특급권, 2 신칸센, 3 버스, 4 예약 고속버스, 5 배"""
    if kind in FLAGS: return FLAGS[kind]
    return 1 if kind == EXPRESS and agency in PAID else 0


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


CITY_KM = 6  # 택시 경로에서 시내 속도로 달린다고 보는 거리 (양 끝 합)


def taxi_seconds(sec, m, kmh):
    """막히지 않을 때의 시간에 시내 구간 정체를 더함"""
    if sec is None or not m: return sec
    part = min(m, CITY_KM * 1000)
    return sec + max(0, part / (kmh / 3.6) - part * sec / m)


def clock(t):
    h, m = t.split(":"); return int(h) * 3600 + int(m) * 60


def add_transit(data, weekend, stops, con, trips):
    """transit.json 의 버스·배를 철도 시간표에 섞는다"""
    for i, l in enumerate(data["lines"]):
        runs = []
        if "mins" in l:
            t = clock(l["first"])
            while t <= clock(l["last"]):
                runs.append((l["stops"], [t + 60 * x for x in l["mins"]]))
                if l.get("both"): runs.append((l["stops"][::-1], [t + 60 * (l["mins"][-1] - x) for x in l["mins"][::-1]]))
                t += l["every"] * 60
        else:
            for row in (l.get("hol") if weekend and l.get("hol") else l["week"]):
                at = [(s, clock(t)) for s, t in zip(l["stops"], row.split()) if t != "-"]
                runs.append(([s for s, _ in at], [t for _, t in at]))
        for k, (names, times) in enumerate(runs):
            trip = f"x{i}-{k}"; trips[trip] = (f"{l['company']} {l['name']}", l["kind"])
            for a, b, t, u in zip(names, names[1:], times, times[1:]): con.append((t, u, "x:" + a, "x:" + b, trip))
        for s in l["stops"]: stops["x:" + s] = (*data["stops"][s][1:], s)
    con.sort()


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
    trips = {r[c]: routes[r[a]] for r in it if r[b] in active}
    it = rows("stop_times.txt"); a, b, c, d = cols(it, "trip_id", "arrival_time", "departure_time", "stop_id")
    sec = lambda t: int(t[:-6]) * 3600 + int(t[-5:-3]) * 60 + int(t[-2:])
    con, prev = [], None
    for r in it:
        if r[a] not in trips: prev = None; continue
        ok = r[d] in stops
        if prev and prev[0] == r[a] and ok:
            dep, arr = prev[2], sec(r[b])
            if LONG_DEPARTS[0] <= dep: con.append((dep, arr, prev[1], r[d], r[a]))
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


def latest(args):
    """목적지 하나에 닿는 막차: 각 출발지에서 늦어도 나서야 하는 시각 (분). 특급·예약 버스는 뺀다"""
    goal, egress, access, back, con = args
    at = {s: 1 << 30 for s, _ in egress}       # 이 역에 도착만 하면 됨
    board, on = {}, set()                       # board: 이 시각까지 그 역에 있으면 탈 수 있음
    for dep, arr, u, v, trip in reversed(con):
        ok = trip in on or v in at or arr + CHANGE <= board.get(v, -1)
        if not ok:
            ok = any(arr + w + CHANGE <= board.get(x, -1) for x, w in back.get(v, ()))
        if ok:
            on.add(trip)
            if dep > board.get(u, -1): board[u] = dep
    out = {}
    for o, stops in access.items():
        t = [board[s] - ENTER - w for s, w in stops if s in board]
        if t and o != goal: out[o] = max(t) // 60
    return goal, out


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
    sunday = day + datetime.timedelta(days=3)
    extra = json.loads((d / "transit.json").read_text())
    stops, con, trips = load_rail(gtfs, box, day.strftime("%Y%m%d"))
    stops2, con2, trips2 = load_rail(gtfs, box, sunday.strftime("%Y%m%d"))
    add_transit(extra, False, stops, con, trips); add_transit(extra, True, stops2, con2, trips2)
    stops.update(stops2)
    print(city, "장소", n, "역", len(stops), "운행 구간", len(con), "기준일", day)

    walk, meters = table("foot", pts)
    # 경로 서버는 배도 '걷는 길'에 넣는다. 걷는 속도(시속 6.5km)를 넘으면 배를 탄 것이라 뺀다
    walk = [[None if w and m and m / w > 1.8 else w for w, m in zip(*r)] for r in zip(walk, meters)]
    car, km = table("car", pts)
    kmh = extra["taxi"]["kmh"]
    car = [[taxi_seconds(car[i][j], km[i][j], kmh) for j in range(n)] for i in range(n)]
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
    paid = lambda t: t[1] in (SHINKANSEN, COACH) or t[1] == EXPRESS and t[0] in PAID
    noon = lambda con, trips: [c for c in con if not paid(trips[c[4]]) and DEPARTS[0] <= c[0] <= DEPARTS[-1] + HORIZON]
    late = lambda con, trips: [c for c in con if not paid(trips[c[4]]) and c[0] >= 43200]
    mid = lambda x: sorted(x)[len(x) // 2] if len(x) >= 4 else None
    with multiprocessing.Pool() as pool:
        week, week2 = noon(con, trips), noon(con2, trips2)
        jobs = lambda c, t: [(i, access[i], egress, foot, c, t, DEPARTS) for i in range(n)]
        rail = {i: {j: mid(x) for j, x in f.items() if mid(x)} for i, f in pool.map(scan, jobs(week, trips), chunksize=2)}
        rail2 = {i: {j: mid(x) for j, x in f.items() if mid(x)} for i, f in pool.map(scan, jobs(week2, trips2), chunksize=2)}
        # 40분 넘게 걸리거나 못 가는 곳은 신칸센·특급·예약 버스도 찾는다
        far = {i: [j for j in range(n) if j != i and access[j] and (j not in rail[i] or rail[i][j][0] > 2400)] for i in range(n) if access[i]}
        day_con = [c for c in con if c[0] <= LONG_DEPARTS[-1] + HORIZON]
        fast = {i: {j: min(x) for j, x in f.items()} for i, f in pool.map(scan, [(i, access[i], {j: access[j] for j in v}, foot, day_con, trips, LONG_DEPARTS) for i, v in far.items() if v], chunksize=2)}
        last = [dict(pool.map(latest, [(j, access[j], egress, foot, c) for j in range(n)], chunksize=4)) for c in (late(con, trips), late(con2, trips2))]

    used, paths, path_at, rows = {}, [], {}, []
    minutes = lambda s: None if s is None else max(1, round(s / 60))
    for i in range(n):
        row = []
        for j in range(n):
            w, c = minutes(walk[i][j]), minutes(car[i][j])
            def path(found):
                key = tuple((stops[a][2], stops[b][2], ag, FLAG(ag, ty)) for a, b, ag, ty in found[1])
                for a, b, _, f in key:
                    if f < 3: used[a] = used.get(a, 0) + 1; used[b] = used.get(b, 0) + 1
                if key not in path_at: path_at[key] = len(paths); paths.append(key)
                return path_at[key]
            r, r2, f = rail[i].get(j), rail2[i].get(j), fast.get(i, {}).get(j)
            if i == j: r = r2 = f = None
            slow = r is None or r[0] > 5400           # 한 시간 반이 넘으면 빠른 편을 기본으로
            if f and slow: r, f = f, None
            if f and not (f[0] <= r[0] - 900 and any(paid(x[2:]) for x in f[1])): f = None
            if r and w is not None and w <= minutes(r[0]): r = r2 = f = None  # 걷는 게 빠르면 필요 없음
            cell = [w, None if meters[i][j] is None else round(meters[i][j]), c]
            cell += [minutes(r[0]), path(r)] if r else [None, None]
            cell += [None if km[i][j] is None else round(km[i][j] / 100)]
            cell += [minutes(f[0]), path(f)] if f else [None, None]
            sun = minutes(r2[0]) if r and r2 and not slow else None
            cell += [sun if sun and abs(sun - cell[3]) >= 3 else None]
            for l in last: cell.append(l[j].get(i) if r and not any(paid(x[2:]) for x in r[1]) else None)
            row.append(cell)
        rows.append(row)
    return d, day, [p["id"] for p in places], rows, paths, used, [places[i]["id"] for i in far_ids if access[i]]


def main():
    gtfs, cities = sys.argv[1], sys.argv[2:] or ["osaka", "fukuoka"]
    for c in cities:
        d, day, ids, rows, paths, used, far = run(c, gtfs)
        # 한 쌍 = "걷는 분,거리 m,택시 분,대중교통 분,경로,택시 거리(100m),빠른 편 분,경로,일요일 분,평일 막차,일요일 막차(0시부터 분)"
        enc = [";".join(",".join("" if v is None else str(v) for v in x).rstrip(",") for x in row) for row in rows]
        out = {"day": str(day), "ids": ids, "far": far, "paths": [[list(l) for l in p] for p in paths], "rows": enc}
        ko = json.loads((ROOT / "site/stations_ko.json").read_text())
        print("한글 이름 없는 역:", " ".join(sorted(x for x in used if x.split("(")[0] not in ko)))
        (d / "moves.json").write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")) + "\n")
        print(c, "경로", len(paths), "역 이름", len(used), (d / "moves.json").stat().st_size // 1024, "KB")


if __name__ == "__main__":
    main()
