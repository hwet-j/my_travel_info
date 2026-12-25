# 작성 규칙

## 1. 어디에 쓰나

| 정보의 성격 | 위치 | 예 |
|---|---|---|
| 나라 어디서나 같은 것 | `countries/<나라>/README.md`, `country.json` | 입국, 세금, 면세, 렌터카 면허 |
| 그 나라의 특정 계절 | `countries/<나라>/seasons/<계절>.md` | 겨울 옷차림, 연말연시 휴무 |
| 도시의 장소·맛집, 도시 기본 정보 | `countries/<나라>/cities/<도시>/city.json` | 관광지, 영업시간, 공항 이동 |
| 도시의 특정 계절 | `city.json`의 `seasons` | 크리스마스 마켓 날짜 |
| 여러 도시에 걸친 주제 | `countries/<나라>/themes/<주제>.md` | 치이카와 굿즈샵 |
| 한 번의 실제 여행 | `countries/<나라>/trips/<연도>-<계절>-<도시>/README.md` | 항공편, 숙소, 일차별 일정, 예산 |

- 폴더·파일 이름은 영문 소문자와 `-`만 씁니다 (`countries/japan/cities/osaka`). 내용은 한국어.
- 계절 이름: `spring`, `summer`, `autumn`, `winter`
- 여행 폴더 이름: `2026-winter-osaka`, 두 도시를 이어 가면 `2027-spring-tokyo-kyoto`
- 도시 `README.md`, `<도시>.kml`, `site/index.html`, `docs/index.html`, `data/`는 **자동 생성**이라 직접 고치지 않습니다.
- 데이터를 고친 뒤 `python3 site/build.py` → 커밋 → 푸시하면 앱(APK)에도 반영됩니다. `data/`도 꼭 같이 커밋하세요.

## 2. 새 도시 추가

1. `templates/city/city.json`을 `countries/<나라>/cities/<도시>/city.json`으로 복사
2. `id`, `name`, `base`(기준점), `map.views`(지도 범위), `places`를 채움
3. `countries/<나라>/country.json`의 `cityOrder`에 도시 id 추가
4. 장소를 추가했거나 좌표를 고쳤으면 이동 시간을 다시 계산: `python3 site/build_moves.py <철도 GTFS zip> <도시 id>` (받는 곳은 파일 머리말). `moves.json`이 바뀜. 버스·고속버스·배 시간표와 택시 요금은 도시 폴더의 `transit.json`에 운행사 공식 자료로 적음
5. `python3 site/build.py` 실행
6. 루트 `README.md` 색인에 링크 추가

## 3. 새 나라 추가

1. `templates/country/`를 `countries/<나라>/`로 복사 (`README.md`, `country.json`)
2. 도시 추가 절차를 따름

## 4. 새 여행 추가

1. `templates/trip/README.md`를 `countries/<나라>/trips/<연도>-<계절>-<도시>/README.md`로 복사
2. 도시 문서 링크(`../../cities/<도시>/README.md`)를 넣으면 빌드할 때 도시 문서에 이 여행이 자동으로 연결됩니다
3. 루트 `README.md`의 '여행별 현황'에 한 줄 추가

## 5. 장소 코드

| 분류 | `cat` | 코드 예 |
|---|---|---|
| 관광 | `s` | 오사카 S1~, 후쿠오카 K1~ |
| 맛집 | `f` | 오사카 F1~, 후쿠오카 M1~ |
| 온천 | `h` | H1~ (도시별로 번호대 구분: 오사카 H1~, 후쿠오카 H11~) |
| 쇼핑 | `p` | P1~ |
| 테마(치이카와 등) | `c` | 오사카 C1~, 후쿠오카 CF1~ |
| 근교 당일치기 | `d` | 도시 코드 그대로 |

한 도시 안에서 코드가 겹치면 빌드가 멈춥니다. 지운 장소의 번호는 재사용하지 않습니다.

## 6. 장소 항목 (`city.json`의 `places`)

| 키 | 필수 | 설명 |
|---|---|---|
| `id`, `cat`, `name` | ✔ | 코드, 분류, 이름 |
| `q` | ✔ | 구글맵 검색어. 현지어 이름이 정확함 (`大阪城天守閣`) |
| `area`, `go`, `stay` | ✔ | 지역, 기준점에서 이동(`도보 …`로 시작하면 도보 길찾기), 머무는 시간 |
| `pro`, `con` | ✔ | 좋은 점, 아쉬운 점 |
| `level` | ✔ | 확인 수준: `official`(운영사·지자체) / `tourism`(공식 관광 사이트) / `media`(여행·맛집 매체) / `none`(미확인) |
| `when`, `note` | | 추천 시간대, 메모 |
| `hours`, `closed`, `price` | | 영업시간, 휴무, 요금 |
| `spend` | | 1인 금액(엔). `{"any": [최소, 최대]}` 또는 `{"lunch": […], "dinner": […]}`에 `basis`(`official` 공식 가격 / `media` 매체 기준 / `guess` 어림)와 `of`(무엇을 포함하는지)를 붙임. 빌드할 때 `price` 앞에 붙어 나옴 |
| `season`, `period` | | 계절 한정이면 계절 이름과 기간 |
| `checked`, `src` | | 확인한 날짜(`2026-12-02`), 출처 `[["이름", "URL"], …]` |
| `lat`, `lng` | | 지도 표시용 좌표 (대략값이면 충분, 없으면 지도에서 빠짐) |
| `district` | | 도시의 `districts` 중 하나의 id (지역별 보기·검색) |
| `station` | | 가까운 역과 걸리는 시간 (검색 대상) |
| `tags` | | 검색 키워드 목록. 띄어쓰기 없이 (`비오는날`, `24시간`, `줄서는맛집`) |
| `items` | | 맛집은 대표 메뉴, 관광지는 볼거리·요금 `[["이름", "가격 또는 빈칸"], …]`. 가격은 확인한 것만 |
| `tip` | | 알아두면 좋은 한 줄 |
| `phone` | | 가게 전화번호 (일본 국내 형식, 앱에서 누르면 +81로 전화) |
| `address` | | 일본어 주소 |
| `img` | | 사진 `{"f": 파일, "by": 찍은 사람, "lic": 라이선스, "url": 원본 페이지, "ref": 참고 사진이면 true, "cap": 무엇의 사진인지}`. 파일은 `data/img/`에 가로 640px JPG로. 위키미디어 공용처럼 재사용이 허용된 사진만 쓰고, 블로그·구글 지도 사진과 별점은 넣지 않음 |

## 7. 도시·나라에 더 넣을 수 있는 것

| 위치 | 키 | 설명 |
|---|---|---|
| `city.json` | `districts` | 지역 안내 `[{"id", "name", "desc", "tags"}]` |
| `city.json` | `itineraries` | 앱에서 복사해 편집하는 추천 일정. `days[].stops` 는 `["시간", "장소 코드 또는 null", "직접 적은 할 일", "메모"]` |
| `country.json` | `emergency` | 긴급 연락처 `[["이름", "번호"]]` (앱 '도구'에서 누르면 전화) |
| `country.json` | `checklist` | 준비물 `[{"group", "items"}]` (앱 '도구'에서 체크) |

## 8. 확인 표시

- **✔**: 문서 본문에서 웹으로 확인한 값
- 장소의 `level`·`checked`·`src`: 영업시간·요금을 어디서 언제 확인했는지
- 정보가 출처마다 다르면 범위로 쓰고 "(매체별 차이)"라고 적습니다
