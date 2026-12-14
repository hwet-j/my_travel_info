# 여행 노트 (안드로이드 앱)

저장소의 여행 데이터를 휴대폰에서 보는 앱입니다. Kotlin + Jetpack Compose(Material 3).

## 데이터가 최신으로 유지되는 방식

```
countries/.../city.json (원본) ──python3 site/build.py──▶ data/index.json, data/cities/*.json ──git push──▶ GitHub
                                                                                                    │
앱 실행 / 아래로 당겨 새로고침 ◀── raw.githubusercontent.com/hwet-j/my_travel_info/HEAD/data/ ◀────────┘
```

- 앱은 실행할 때와 홈 화면을 아래로 당길 때 GitHub의 `data/index.json`을 읽습니다. `version`이 바뀌었으면 도시 파일을 새로 받아 휴대폰에 저장합니다.
- 그래서 **데이터를 고치고 푸시만 하면 앱을 다시 설치하지 않아도** 내용이 바뀝니다. GitHub 쪽 캐시 때문에 반영까지 최대 5분쯤 걸릴 수 있습니다.
- 인터넷이 없으면 마지막으로 받은 데이터를, 처음 실행이면 APK 안에 들어 있는 사본을 보여 줍니다.
- 앱 화면에 새 항목(예: 새 분류, 새 화면)을 넣을 때만 APK를 다시 빌드합니다.

## 화면

- **홈**: 나라별 도시 카드, 여행 계획 목록, 데이터 업데이트 날짜
- **도시**: 장소(검색, 분류·계절 한정·저장 필터) / 동선(구글 지도로 경로 열기) / 정보(기본 정보, 예상 경비, 계절, 나라 공통, 예약 순서)
- **장소**: 이동·머무는 시간, 영업시간·휴무·요금, 좋은 점·아쉬운 점, 확인 출처, 구글 지도 열기·길찾기
- 별(★)로 저장한 곳은 휴대폰에만 남습니다. 다크 모드 지원.

## 빌드

```bash
python3 site/build.py                 # data/ 갱신 (앱에 넣을 사본도 여기서 나옴)
cd android && ./gradlew assembleRelease
```

결과물: `android/app/build/outputs/apk/release/app-release.apk`

- Android SDK 35 필요 (`local.properties`의 `sdk.dir`)
- 서명은 빌드한 컴퓨터의 디버그 키를 씁니다. 다른 컴퓨터에서 빌드한 APK로 업데이트하려면 기존 앱을 지우고 설치해야 합니다 (저장한 별이 지워짐). 데이터 업데이트에는 영향 없습니다.

## 화면 확인 (에뮬레이터 없이)

```bash
cd android && ./gradlew testDebugUnitTest -Proborazzi.test.record=true
```

`app/build/shots/`에 홈·도시·장소·다크 모드 스크린샷이 저장됩니다 (`app/src/test/.../ScreensTest.kt`).
