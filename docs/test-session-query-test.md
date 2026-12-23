# 시험 가동 목록·상세 조회 API 검증

- 검증일: 2026-12-23 (KST)
- 작업 브랜치: `feat/57-test-session-query`
- 대상: A39 목록, A38 상세
- 인증: 생산·품질 담당자의 사용자 JWT

## API 계약

```http
GET /api/v1/machines/M01/test-sessions?alertId=1&page=0&size=20
GET /api/v1/machines/M01/test-sessions/1
Authorization: Bearer {accessToken}
```

번호는 예시이며, 실제 설비와 대응 건·시험 ID를 사용한다.

목록은 `{items, page, size, total}`이며 각 항목은 다음 필드를 갖는다.

```text
id, alertId, status, targetCount, completedCount, okCount,
spcAbnormalCount, unevaluatedCount, startedAt, endedAt, eligibleForResume
```

상세는 프론트 `mock/README.md`의 A38 계약에 맞춘다.

```text
session: {id, alertId, startedAt, endedAt}
status, targetCount, completedCount, okCount, spcAbnormalCount, unevaluatedCount
checks: [{name, passed, detail}]
beforeAfter: {
  finalTorqueNm: {before, after},
  finalAngleDeg: {before, after},
  totalTimeSec: {before, after}
}
eligibleForResume
```

ID는 문자열, 시각은 UTC 오프셋이 있는 ISO 8601이다. 상태와 checks는 저장값을 반환하고,
건수는 같은 설비·시험의 TEST 결과에서 집계한다. 조회로 판정을 바꾸지 않는다.
로컬 시드 시험 #101은 실제 시험 체결 없이 PASSED 상태만 넣은 가상 기록이므로,
그 기록의 완료 건수를 목표 건수로 꾸며 반환하지 않는다.

## 비교와 재가동 가능 여부

- 조치 전 비교 표본: 시험 시작 시각 전 같은 설비의 PRODUCTION 결과 중 최신 targetCount건.
  시작 전이면 시험 생성 시각을 기준으로 한다. 이는 실제 외부 조치 완료 시각을 추적한 구간이 아닌 비교용 정의다.
- 조치 후 표본: 해당 시험에 수집된 TEST 결과 전체. 다른 시험·설비는 제외한다.
- 각 지표의 NULL은 AVG에서 제외한다. 유효한 값이 전혀 없으면 null이며 0으로 대체하지 않는다.
- eligibleForResume: 설비 STOPPED, 대기 명령·진행 중 시험 없음, 현재 열린 REVIEWED 대응 건의 마지막 시험,
  PASSED·정지 확인·마지막 경보 이후 종료를 모두 충족해야 한다.
- 시험 통과 근거는 기존 START 검증과 동일한 `isResumeEvidence` 조건을 공유한다.
  종료된 대응 건의 과거 시험은 현재 재가동 근거로 표시하지 않는다.
- 조회 후 상태가 달라질 수 있으므로 실제 START 등록 시 기존 제어 API가 다시 검증한다.

## 자동 테스트 결과

```powershell
.\mvnw.cmd test
```

- 전체 353개 통과: 실패 0, 오류 0, 건너뜀 0
- 신규 `TestSessionQueryControllerTest`: 38개 통과
- 별도 Testcontainers MySQL 8.4에서 실행
- 실행 로그: `target/test-session-query-test-run.log` (Git 제외)

검증 범위:

- 생산·품질 담당자 응답 형식 및 문자열 ID·시각
- 설비별 분리, alertId 필터, 생성 시각·ID 최신순 정렬
- 페이지 기본값·최대 크기·전체 건수·빈 페이지·큰 페이지 번호
- 진행 중·통과·실패·취소·대기 상태 및 실제 완료·OK·SPC 이상·미평가 건수
- checks 보존, 반복 조회 후 시험·설비·통신 시각 불변
- 비교 표본 범위·개수·종료 시각 경계·결측 평균
- 현재 유효한 마지막 시험만 eligibleForResume=true
- 승인 전·정지 미확인·종료 시각 없음·새 경보·새 실패 시험·진행 중 시험·대기 명령·가동 중 상태의 재가동 차단
- 각 차단 조건에서 실제 START API도 409를 반환하는지 대조
- 없는 설비·시험·다른 설비의 시험 404, 잘못된 인자 400, 미인증·설비 키만 사용한 요청 401

기존 `TestSessionControllerTest`의 통합 흐름에도 조회 검증을 추가했다.
TEST 명령 생성 후 PENDING 목록, 9건 수집 후 RUNNING 상세,
10건 완료와 실제 STOP ACK 후 PASSED·checks 5개·재가동 가능 여부를 확인한다.

## 프론트 확인 방법과 범위

1. 최신 코드의 백엔드를 일반 local 실행 명령으로 재시작한다. 키 재발급 옵션은 붙이지 않는다.
2. LINEYE-FE에서 `npm run dev`를 사용한다. `dev:mock`은 실제 데이터 검증에 사용하지 않는다.
3. 이미 API 미구현 안내를 본 탭은 한 번 새로고침한다.
4. 사용자 JWT로 로그인하여 `/machines/M01/tests` 및 해당 시험 상세 화면을 확인한다.

이번 작업은 백엔드 응답 계약과 수집·판정·조회 통합 테스트를 검증했다.
실제 브라우저 화면 조작 및 가상 설비 Main 실행은 이번 검증에 포함하지 않았다.
