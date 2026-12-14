# 여행 정보 모음

나라 → 도시 → 계절 → 실제 여행 순서로 정리한 개인 여행 자료입니다. 새 나라·도시·여행을 계속 추가할 수 있게 구성했습니다. 추가하는 방법은 [GUIDE.md](GUIDE.md)에 있습니다.

## 색인

| 나라 | 도시 | 계절 | 여행 | 테마 |
|---|---|---|---|---|
| [일본](countries/japan/README.md) | [오사카](countries/japan/cities/osaka/README.md) · [후쿠오카](countries/japan/cities/fukuoka/README.md) | [겨울](countries/japan/seasons/winter.md) | [2026 겨울 오사카](countries/japan/trips/2026-winter-osaka/README.md) · [2026 겨울 후쿠오카](countries/japan/trips/2026-winter-fukuoka/README.md) | [치이카와 굿즈샵](countries/japan/themes/chiikawa.md) |

## 여행별 현황

| 여행 | 시기 | 상태 | 인원·기간 | 1인 예상 경비 (항공·숙박 제외) |
|---|---|---|---|---|
| [2026 겨울 오사카](countries/japan/trips/2026-winter-osaka/README.md) | 2026 겨울 | 계획 중 | 2인, 3박 4일 | 약 4~5.5만 엔 (USJ 익스프레스 포함 시 5.5~7만) |
| [2026 겨울 후쿠오카](countries/japan/trips/2026-winter-fukuoka/README.md) | 2026 겨울 | 계획 중 | 2인, 3박 4일 | 약 3~4.5만 엔 (료칸 1박 시 +2~4만) |

## 폴더 구조

```
countries/
  <나라>/
    README.md            나라 공통 (입국, 세금, 면세, 교통, 렌터카, 예절)
    country.json         나라 공통 데이터 (웹 페이지 '준비' 탭)
    seasons/<계절>.md     그 나라의 계절 정보 (spring / summer / autumn / winter)
    themes/<주제>.md      도시를 넘나드는 주제 (예: 치이카와 굿즈샵)
    cities/<도시>/
      city.json          도시 정보와 장소 목록. 이 파일이 원본
      README.md          (자동 생성) 도시 문서
      <도시>.kml          (자동 생성) 구글 '내 지도' 가져오기용
    trips/<연도>-<계절>-<도시>/
      README.md          실제 여행: 항공, 숙소, 일정, 예산
      *.pdf              인쇄용 자료
data/
  index.json             (자동 생성) 앱이 읽는 목록과 버전
  cities/<나라>-<도시>.json (자동 생성) 앱이 읽는 도시 데이터
android/                 안드로이드 앱 (Kotlin, Jetpack Compose)
docs/
  index.html             (자동 생성) GitHub Pages로 공개되는 웹 페이지
site/
  build.py               문서·지도·웹 페이지 생성
  template.html          웹 페이지 틀
  index.html             (자동 생성) 휴대폰용 여행 지도 페이지
templates/               새 나라·도시·여행을 만들 때 복사할 빈 틀
```

## 안드로이드 앱

[android/](android/README.md): 이 저장소의 `data/`를 GitHub에서 바로 읽어 와서, 데이터만 푸시하면 앱을 다시 설치하지 않아도 최신 정보가 보입니다. APK는 [Releases](https://github.com/hwet-j/my_travel_info/releases)에서 받습니다.

## 웹 페이지

휴대폰용 여행 지도: 장소 목록, 도식 지도, 동선, 준비물. 장소마다 구글맵 열기·길찾기 버튼이 있습니다.

- GitHub Pages (누구나 열람): https://hwet-j.github.io/my_travel_info/ — `docs/index.html`
- claude.ai 아티팩트 (본인 전용): https://claude.ai/artifact/9R9fbZLgfca2YVMgHfxEj1 — `site/index.html`

## 데이터를 고친 뒤

```bash
python3 site/build.py
```

도시 README, KML, 웹 페이지, 앱 데이터(`data/`)가 한 번에 다시 만들어집니다. 푸시하면 앱에도 반영됩니다. 빠진 값, 코드 중복, 동선의 없는 코드가 있으면 오류를 보여 주고 멈춥니다.
