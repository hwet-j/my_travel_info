# 작업 규칙

- git 커밋, 브랜치, PR은 저장소 주인 계정(`hwet-j`)으로만 진행합니다. 커밋 메시지와 PR 본문에 Claude 관련 표기(Co-Authored-By, Claude-Session 링크, "Generated with Claude Code" 문구)를 넣지 않습니다. 브랜치 이름에도 claude를 넣지 않습니다.
- 커밋 작성자: `hwet-j <81364742+hwet-j@users.noreply.github.com>`
- 폴더 구조와 데이터 규칙은 `GUIDE.md`를 따릅니다. 도시 정보는 `city.json`을 고친 뒤 `python3 site/build.py`로 문서·KML·웹 페이지를 다시 만듭니다.
- 사실 정보(영업시간, 요금, 날짜)는 최신 공식 자료로 확인하고, 확인 수준과 출처를 `level`, `checked`, `src`에 남깁니다.
