# LINEYE-BE

## 로컬 실행 방법

### 사전 준비

- JDK 17
- Docker Desktop (실행 중이어야 합니다)

### 1. DB 실행

```bash
cp .env.example .env          # Windows PowerShell: Copy-Item .env.example .env
docker compose up -d
docker compose ps             # STATUS가 healthy인지 확인
```

- DB는 MySQL 8.4이고, PC에 설치된 MySQL과 겹치지 않도록 **3307** 포트를 사용합니다.
- 예전에 만든 `.env`가 있다면 `DB_PORT=3307`로 바꿔 주세요.

### 2. 서버 실행

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=local      # Windows: .\mvnw spring-boot:run "-Dspring-boot.run.profiles=local"
```

- `local` 프로필은 테스트 계정(시드)을 함께 넣습니다. IntelliJ는 Run 설정의 Active profiles에 `local`을 적습니다.
- 실행 시 Flyway가 `src/main/resources/db/migration`의 SQL을 자동 적용합니다.
- 확인: `curl localhost:8080/actuator/health` → `"status":"UP"` (PowerShell은 `curl.exe`)
- 브랜치를 바꾼 뒤 처음 실행할 때는 `./mvnw clean spring-boot:run`을 사용합니다. (이전 빌드 파일 정리)

### 3. 테스트

```bash
./mvnw test                   # Docker가 켜져 있어야 합니다 (Testcontainers)
```

### 설비 API Key 등록 (필요할 때 한 번)

DB를 켜 두고 기존 백엔드를 종료한 뒤, 백엔드 프로젝트 루트에서 실행합니다. M01 키가 이미 있다면 아래 명령으로 M02~M08만 한 번에 등록합니다.

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local" "-Dspring-boot.run.arguments=--equipment.api-key.register-machine-id=M02,M03,M04,M05,M06,M07,M08"
```

- 콘솔에 설비 ID와 `API Key:`가 설비별로 출력되며 백엔드는 계속 실행됩니다.
- 각 원본 키를 설비 프로젝트의 `config/equipment.local.json`에서 같은 ID의 `apiKey`에 넣습니다.
- 기존 단일 ID(`...=M01`)도 지원합니다. 공백은 제거하며 빈 ID와 중복 ID는 거부합니다.
- 대상 중 등록되지 않은 설비가 있으면 이번 요청의 키 변경 전체를 롤백하고 키를 출력하지 않습니다.
- 지정한 설비에 기존 키가 있다면 교체됩니다. 일반 재시작에는 등록 인자를 빼고 위의 서버 실행 명령을 사용합니다.
- 이 등록 기능은 `local` 프로필에서만 실행됩니다.

### DB 접속 정보 (로컬)

| 항목            | 값               |
|-----------------|------------------|
| DB              | MySQL 8.4        |
| Host / Port     | localhost / 3307 |
| Database        | lineye           |
| User / Password | lineye / lineye  |

### 테스트 계정 (local 프로필)

| 아이디    | 비밀번호    | 역할                      |
|-----------|-------------|---------------------------|
| prod01    | lineye1234! | PRODUCTION (생산 담당자)  |
| prod02    | lineye1234! | PRODUCTION (생산 담당자)  |
| quality01 | lineye1234! | QUALITY (품질관리 담당자) |

- 회원가입(A26)은 항상 PRODUCTION으로 가입됩니다. QUALITY는 DB에서 직접 부여합니다.
  `UPDATE member SET role = 'QUALITY' WHERE login_id = '아이디';` (다음 토큰 재발급부터 반영)
- 탈퇴 기능은 새로 가입한 계정으로 시험합니다. 테스트 계정을 탈퇴시켰다면 `UPDATE member SET active = true WHERE login_id = '아이디';`로 되돌립니다.
- 이상 대응 확인용 데이터도 함께 들어갑니다: 대응 건 1(M01, CLOSED) / 2(M01, NEW) / 3(M02, IN_PROGRESS, prod01 담당) / 4(M03, IN_PROGRESS,
  prod02 담당).
  2번을 접수해 본 뒤 되돌리려면 `UPDATE incident SET status = 'NEW', assignee_id = NULL, version = 0 WHERE id = 2;`
- 조치 기록 확인용 데이터: 대응 건 5(M04, SUBMITTED) / 6(M05, REJECTED)와 조치 기록 1(대응 건 1, APPROVED) / 2(대응 건 4, DRAFT, prod02) /
  3(대응 건 5, SUBMITTED, 검토 대기) / 4(대응 건 6, REJECTED, 반려 사유 있음). 대응 건 3(prod01)에는 기록이 없어 새로 작성해 볼 수 있습니다.
- 제품 품질 확인용 데이터: 제품 P-SEED-001~011. 보류(HOLD) 001·002·005, 준비(READY) 003·006, 대기(WAITING) 010(왼쪽만 체결, 대응 건 3의
  영향 후보), 검사 결과가 있는 보류 007(PASS, 승인 가능)·008(FAIL, 폐기 가능)·009(INCONCLUSIVE, 승인·폐기 불가), 끝난 제품 004(SCRAPPED)·011(APPROVED).
  시드는 파일 내용이 바뀔 때만 다시 실행되므로, 시험한 뒤 처음 상태로 되돌리려면 아래 "DB 초기화"를 하고 서버를 다시 켭니다.
- AI 분석 확인용 데이터: 체결 단계 측정값, SPC 기준(`S04_STANDARD` 좌·우 × 3지표)·평가, AI 분석 기록 1(대응 건 3, 성공) / 2(대응 건 4, 실패
  `AI_TIMEOUT`) / 3(대응 건 없이 M01, 성공). 기준·평가는 화면 확인용 가상 값입니다.
- 대응 종료 확인용 데이터: 보고 승인까지 끝난 대응 건 7(M06 정지, 시험 통과, 보류 제품 P-SEED-012가 남음 → 사용 승인하면 종료 가능) /
  8(M07 가동 중, 제품 처리 끝 → 생산 지속 판단을 기록하면 종료 가능).

### DB 초기화

```bash
docker compose down -v        # 볼륨까지 삭제 → 다음 서버 실행 시 Flyway가 테이블을 다시 생성
docker compose up -d
```

### 예시 데이터 없이 시작하기

```powershell
.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local,empty"
```

- `empty`를 `local`과 함께 켜면 계정, 설비와 API Key, SPC 기준값만 남기고 나머지 기록을 비운 뒤 시작합니다. IntelliJ는 Active profiles에 `local,empty`를
  적습니다.
- 켤 때마다 지워지고 되돌릴 수 없습니다. 이어서 쓸 때는 `local`로만 켭니다.
- 설비 프로그램(LINEYE-equipment)도 끄고 `data/runtime`을 지운 뒤 다시 켭니다. 그대로 두면 화면에는 정지로 나오는데 결과가 계속 들어옵니다.
- 예시 데이터를 다시 넣으려면 위 "DB 초기화"를 합니다. 이때는 직접 만든 계정과 설비 API Key도 지워집니다.

## 인증 (JWT)

| API                         | 하는 일     | 요청                        | 응답                                                |
|-----------------------------|-------------|-----------------------------|-----------------------------------------------------|
| `POST /api/v1/auth/signup`  | 회원가입    | `{loginId, password, name}` | 201 `{id, loginId, name, role}`                     |
| `POST /api/v1/auth/login`   | 로그인      | `{loginId, password}`       | 200 `{accessToken, id, name, role}` + 리프레시 쿠키 |
| `POST /api/v1/auth/refresh` | 토큰 재발급 | 리프레시 쿠키               | 200 `{accessToken}` + 새 리프레시 쿠키              |
| `POST /api/v1/auth/logout`  | 로그아웃    | 리프레시 쿠키               | 204 + 쿠키 삭제                                     |

- **액세스 토큰(15분)**: 응답 본문으로 받아 화면 메모리에만 둡니다(localStorage 사용 금지). 다른 API는 `Authorization: Bearer {accessToken}` 헤더로 호출합니다.
- **리프레시 토큰(7일)**: `refresh_token` 쿠키(HttpOnly, SameSite=Strict, Path=/api/v1/auth)로 오가며, DB에는 SHA-256 해시만 저장합니다. 재발급할
  때마다 새 토큰으로 바뀌고, 쓴 토큰은 다시 쓸 수 없습니다.
- 화면에서는 401을 받으면 `/auth/refresh`로 재발급한 뒤 원래 요청을 다시 보내고, 새로고침 직후에도 먼저 `/auth/refresh`를 호출합니다. 재발급 요청은 동시에 한 번만 보냅니다.
- 오류는 `{code, message, fieldErrors}` 형식입니다. 로그인 필요 401 `UNAUTHENTICATED`, 권한 없음 403 `FORBIDDEN`.

### 내 정보 (로그인 필요)

| API                 | 하는 일            | 요청                                     | 응답                                       |
|---------------------|--------------------|------------------------------------------|--------------------------------------------|
| `GET /api/v1/me`    | 내 정보 조회       | 없음                                     | 200 `{id, loginId, name, role, createdAt}` |
| `PATCH /api/v1/me`  | 이름·비밀번호 변경 | `{name?, currentPassword, newPassword?}` | 200 (조회와 같은 모양)                     |
| `DELETE /api/v1/me` | 탈퇴               | `{currentPassword}`                      | 204 + 쿠키 삭제                            |

- 대상 회원은 액세스 토큰으로 정합니다. 역할(role)은 바꿀 수 없습니다.
- 현재 비밀번호가 틀리면 400 `INVALID_INPUT`, `fieldErrors`에 `currentPassword`가 담깁니다.
- 비밀번호를 바꾸거나 탈퇴하면 모든 기기의 리프레시 토큰이 지워집니다. 화면은 응답을 받으면 다시 로그인하도록 안내합니다.
- 탈퇴는 계정 비활성화입니다(기록 보존). 같은 아이디로 다시 가입할 수 없습니다.
- DELETE도 본문을 보냅니다. axios는 `axios.delete('/api/v1/me', { data: { currentPassword } })`처럼 `data`에 넣습니다.

### 설비 상세 (로그인 필요)

| API                         | 하는 일        | 요청                  | 응답                                                             |
|-----------------------------|----------------|-----------------------|------------------------------------------------------------------|
| `GET /api/v1/machines/{id}` | 설비 상세 조회 | Path `id` (예: `M01`) | 200 `{id, name, reportedState, reportedAt, lastSeenAt, version}` |

- 생산·품질 담당자 모두 사용자 JWT(`Authorization: Bearer {accessToken}`)로 조회합니다. 설비 API Key로 호출하는 수집 API와 별개입니다.
- `reportedState`는 DB에 저장된 마지막 보고 상태입니다: `STOPPED`, `RUNNING`, `FAULT_STOPPED`, `TEST_RUNNING`.
- `reportedAt`은 마지막 상태 보고 시각, `lastSeenAt`은 서버가 마지막으로 설비 통신을 확인한 시각입니다. 아직 이력이 없으면 `null`입니다.
- 조회 요청 자체는 설비 상태·통신 시각·version을 변경하지 않습니다. START·STOP은 명령 등록 후 설비의 ACK가 반영되면 조회 상태가 바뀝니다.
- `version`은 제어 명령 등록 시 사용하는 현재 설비 버전입니다. API Key와 해시값은 응답에 포함하지 않습니다.
- 존재하지 않는 설비는 404 `NOT_FOUND`, 로그인하지 않은 요청은 401 `UNAUTHENTICATED`입니다.

```http
GET /api/v1/machines/M01
Authorization: Bearer {accessToken}
```

응답 예시 (아직 통신하지 않은 설비):

```json
{
  "id": "M01",
  "name": "1호기",
  "reportedState": "STOPPED",
  "reportedAt": null,
  "lastSeenAt": null,
  "version": 0
}
```

### 시험 가동 조회 (로그인 필요)

| API                                                       | 하는 일              | 요청                        | 응답                                                                                                                                      |
|-----------------------------------------------------------|----------------------|-----------------------------|-------------------------------------------------------------------------------------------------------------------------------------------|
| `GET /api/v1/machines/{id}/test-sessions`                 | 시험 가동 목록 (A39) | Query `alertId, page, size` | 200 `{items, page, size, total}`                                                                                                          |
| `GET /api/v1/machines/{id}/test-sessions/{testSessionId}` | 시험 가동 상세 (A38) | Path 설비 ID·시험 ID        | 200 `{session, status, targetCount, completedCount, okCount, spcAbnormalCount, unevaluatedCount, checks, beforeAfter, eligibleForResume}` |

- 생산·품질 담당자 모두 사용자 JWT로 조회합니다. 설비 API Key는 사용할 수 없습니다.
- `alertId`는 개별 경보가 아닌 대응 건(incident) ID입니다. 목록은 설비별로 나누고 `createdAt DESC, id DESC`로 정렬합니다.
- `page`는 0부터, `size`는 기본 20·최대 100입니다. 공통 페이지 규칙대로 음수 page는 0, 0 이하 size는 20으로 처리합니다.
- 목록 항목은
  `{id, alertId, status, targetCount, completedCount, okCount, spcAbnormalCount, unevaluatedCount, startedAt, endedAt, eligibleForResume}`
  입니다. ID는 문자열입니다.
- `status`는 저장된 `PENDING`, `RUNNING`, `PASSED`, `FAILED`, `CANCELLED`를 그대로 반환합니다. 건수는 해당 설비·시험의 TEST 체결 결과만 셉니다. 조회로 상태를
  다시 판정하지 않습니다.
- 상세의 `session`은 `{id, alertId, startedAt, endedAt}`이며, `checks`는 DB에 저장된 `{name, passed, detail}` 배열입니다. 아직 판정이 없으면 빈
  배열입니다.
- `beforeAfter`는 `finalTorqueNm`, `finalAngleDeg`, `totalTimeSec` 각각 `{before, after}`를 반환합니다. 비교 기준은 시험 시작 시각(시작 전이면 생성
  시각)입니다.
    - `before`: 기준 시각 **이전**의 같은 설비 PRODUCTION 결과 중 최신 `targetCount`건의 평균입니다. 실제 외부 조치 완료 시각을 수집하는 기능이 없어 이 구간을 비교용 조치 전
      표본으로 정의합니다.
    - `after`: 해당 시험의 TEST 결과 전체 평균입니다. 진행 중이면 지금까지 수집된 결과를 사용합니다. 다른 시험과 다른 설비는 제외합니다.
    - 각 지표의 결측값은 평균에서 제외하고, 값이 전혀 없으면 `null`입니다. 0으로 대체하지 않습니다.
- `eligibleForResume`은 **해당 시험이 지금 START의 근거로 사용 가능한지**를 나타냅니다. 설비가 STOPPED이고 대기 명령·진행 중 시험이 없으며, 현재 열린 REVIEWED 대응 건의
  마지막 시험이 PASSED·정지 확인·마지막 경보 이후 종료 조건을 충족해야 true입니다. 시험 통과 조건은 기존 START 검증과 공유합니다.
- 존재하지 않는 설비·시험 및 다른 설비의 시험 상세는 404입니다. 기존 설비의 검색 결과가 없으면 빈 목록·total 0을 반환합니다. 잘못된 alertId·ID 형식은 400, 미인증은 401입니다.
- GET은 시험 상태·저장된 판정·설비 상태·최근 통신 시각을 변경하지 않습니다.
- 조회 후 상태가 달라질 수 있으므로 START 등록 시 제어 API가 다시 검증합니다.
- 프론트 `npm run dev`에서 실제 API를 사용합니다. API 미구현 안내를 이미 본 탭은 한 번 새로고침하여 미구현 캐시를 비웁니다. 실제 시험 검증에는 `dev:mock`을 사용하지 않습니다.

응답 계약·평균 산정 기준·자동 테스트 결과: [시험 가동 조회 검증](docs/test-session-query-test.md).

```http
GET /api/v1/machines/M01/test-sessions?page=0&size=20
Authorization: Bearer {accessToken}
```

### 체결 결과 목록 (로그인 필요)

| API                | 하는 일             | 요청                                                                                         | 응답                             |
|--------------------|---------------------|----------------------------------------------------------------------------------------------|----------------------------------|
| `GET /api/v1/runs` | 체결 결과 목록 조회 | Query `machineId, productId, runId, position, result, spcStatus, mode, from, to, page, size` | 200 `{items, page, size, total}` |

- 생산·품질 담당자 모두 사용자 JWT(`Authorization: Bearer {accessToken}`)로 조회합니다. 미인증 요청은 401이며 설비 API Key로 대신할 수 없습니다.
- `machineId=M01`이면 M01 결과만 조회합니다. 생략하면 전체 설비를 조회합니다. `productId`와 `runId`는 정확히 일치하는 값으로 검색합니다.
- `mode` 기본값은 `PRODUCTION`입니다. 시험 가동 결과는 `mode=TEST`로 별도 조회합니다.
- `position`은 `L`/`R`, `result`는 `OK`/`NOK`, `spcStatus`는 `NORMAL`/`ABNORMAL`/`NOT_EVALUATED`입니다. 잘못된 값은 400
  `INVALID_INPUT`입니다.
- 기간은 체결 종료 시각(`endedAt`) 기준 `[from, to)`입니다. ISO 8601 시각을 사용하며 URL에 직접 넣는 `+`는 `%2B`로 인코딩합니다(axios `params`는 자동 처리).
- 정렬은 `endedAt DESC, runId DESC`입니다. `page`는 0부터, `size` 기본값은 20이고 최대 100입니다. 음수 page는 0, 0 이하 size는 20으로 처리합니다.
- `total`은 페이지 크기와 관계없이 검색 조건에 맞는 전체 결과 수입니다. 결과가 없으면 `items: []`, `total: 0`입니다.
- 각 항목은
  `{runId, machineId, productId, sequence, position, mode, testSessionId, startedAt, endedAt, receivedAt, result, finalTorqueNm, finalAngleDeg, totalTimeSec, spcStatus}`
  입니다. `runId`는 수집 시 보낸 `eventId`이며, `testSessionId`는 문자열 또는 `null`입니다.
- 측정값은 숫자 또는 `null`입니다. 결측값을 0으로 바꾸지 않습니다. SPC 상태는 DB의 저장값을 반환하며, 현재 수집 API로 저장한 결과는 `NOT_EVALUATED`입니다.
- 조회는 데이터를 저장하거나 변경하지 않습니다. DB 저장은 설비의 `POST /api/v1/ingest/runs`가 담당합니다.

M01의 최신 20건 조회:

```http
GET /api/v1/runs?machineId=M01&page=0&size=20
Authorization: Bearer {accessToken}
```

프론트 호출 예시 (로그인 응답의 `accessToken` 사용):

```javascript
const {data} = await axios.get('/api/v1/runs', {
    params: {machineId: 'M01', page: 0, size: 20},
    headers: {Authorization: `Bearer ${accessToken}`}
});
// data.items를 화면 목록으로 표시하고 data.total로 페이지 수를 계산합니다.
```

화면 갱신 시 같은 조건으로 다시 조회해 최신 페이지를 교체합니다. 새 결과가 추가되면 페이지 위치가 달라질 수 있으므로 폴링 결과를 기존 목록에 그대로 누적하지 않습니다. 프론트 개발 서버가 다른 포트라면
`/api` 요청을 백엔드로 전달하는 개발 프록시 설정이 필요합니다.

자동 테스트 및 로컬 M01 조회 결과: [체결 결과 조회 API 검증](docs/run-query-test.md).

### 이상 대응 (로그인 필요)

| API                                    | 하는 일             | 요청                                                              | 응답                                                                                                          |
|----------------------------------------|---------------------|-------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|
| `GET /api/v1/alerts`                   | 대응 건 목록        | Query `from, to, machineId, type, status, assigneeId, page, size` | 200 `{items, page, size, total}`                                                                              |
| `GET /api/v1/alerts/{id}`              | 대응 건 상세        | 없음                                                              | 200 `{incident, alerts, runs, relatedProductCount, responses, analyses, productionDecisions, allowedActions}` |
| `POST /api/v1/alerts/{id}/claim`       | 접수 (생산 담당자)  | `{version}`                                                       | 200 `{incident}`                                                                                              |
| `GET /api/v1/alerts/{id}/related-runs` | 영향 가능 작업 후보 | Query `from, to, page, size`                                      | 200 `{items, total}`                                                                                          |

- `/alerts/{id}`의 id는 개별 경보가 아니라 **대응 건** id입니다. 같은 설비의 끝나지 않은 대응 건 하나에 경보가 여러 개 묶입니다.
- id는 숫자 문자열(`"2"`), `runId`는 UUID입니다. 시각은 `+09:00`이 붙은 ISO 8601이며, 주소에 직접 넣을 때 `+`는 `%2B`로 씁니다(axios `params`는 자동 변환).
- 목록 기간은 최근 경보 시각(`lastAt`) 기준 `[from, to)`이고 최근 순입니다. `type`은 `NOK`·`SPC`·`NOT_EVALUATED`, `status`는 `NEW`·
  `IN_PROGRESS`·`SUBMITTED`·`REVIEWED`·`REJECTED`·`CLOSED`입니다.
- 버튼은 `allowedActions`로 표시합니다: `CLAIM`(접수), `WRITE_RESPONSE`(조치 기록 작성), `REVIEW_RESPONSE`(보고 검토, 품질 담당자),
  `LINK_PRODUCTS`(영향 제품 연결·보류, 품질 담당자), `ANALYZE`(AI 분석 요청, 생산 담당자, 종료 전),
  `CONTINUE_PRODUCTION`(생산 지속 판단, 품질 담당자, 종료 전·설비 가동 중), `CLOSE`(종료, 품질 담당자, `REVIEWED`). 서버는 요청 때 다시 검사합니다.
- `analyses`는 이 대응 건의 AI 분석 목록(요청 순)이고, 모양은 AI 분석 목록 항목과 같습니다.
- `productionDecisions`는 생산 지속 판단 이력(판단 순)입니다: `[{id, actorId, actorName, reason, decidedAt}]`.
  종료된 대응 건은 `incident`에 `closedAt`·`closedBy`·`closedByName`·`closeReason`이 있고, 종료 전이면 모두 `null`입니다.
- 접수는 상세에서 받은 `incident.version`을 보냅니다. 409 `STATE_CONFLICT`(이미 접수됨) 또는 `VERSION_CONFLICT`(화면이 오래됨)를 받으면 상세를 다시 불러옵니다.
  품질 담당자는 403입니다.
- `related-runs`는 `from`을 비우면 최초 경보 시각, `to`를 비우면 종료 시각(끝나지 않았으면 지금)을 씁니다. 같은 설비의 정규 생산 작업만, 시간 순입니다. 후보일 뿐 불량 확정이 아닙니다.

### 조치 기록 (로그인 필요)

| API                                  | 하는 일               | 요청                                                                  | 응답                      |
|--------------------------------------|-----------------------|-----------------------------------------------------------------------|---------------------------|
| `GET /api/v1/responses`              | 목록                  | Query `alertId, machineId, authorId, status, q, from, to, page, size` | 200 `{items, total}`      |
| `GET /api/v1/responses/{id}`         | 상세                  | 없음                                                                  | 200 조치 기록 + `reviews` |
| `POST /api/v1/responses`             | 작성 (대응 건 담당자) | `{alertId, title, inspectionNote, cause?, actionNote, analysisId?}`   | 201 조치 기록 (DRAFT, v0) |
| `PATCH /api/v1/responses/{id}`       | 수정 (작성자)         | `{version, title, inspectionNote, cause?, actionNote, analysisId?}`   | 200 조치 기록             |
| `DELETE /api/v1/responses/{id}`      | 삭제 (작성자)         | Query `version`                                                       | 204                       |
| `POST /api/v1/responses/{id}/submit` | 제출 (작성자)         | `{version}`                                                           | 200 조치 기록 (SUBMITTED) |

- 조치 기록:
  `{id, alertId, machineId, title, inspectionNote, cause, actionNote, analysisId, authorId, authorName, status, version, createdAt, updatedAt}`.
  `alertId`는 **대응 건** id입니다. 목록 항목과 대응 건 상세(A08)의 `responses[]`는 본문(점검·원인·조치)을 뺀 모양입니다.
- 상태: `DRAFT`(작성 중) → `SUBMITTED`(검토 대기) → `APPROVED` / `REJECTED`, 반려되면 같은 기록을 고쳐 다시 제출합니다.
- 대응 건당 진행 중(삭제되지 않은) 기록은 1개입니다. 작성은 대응 건이 `IN_PROGRESS`이고 담당자 본인일 때만 되며, 이미 있으면 409 `STATE_CONFLICT`입니다.
- 수정은 작성자 본인의 `DRAFT`·`REJECTED`만, 삭제는 `DRAFT`만 됩니다. 수정은 내용 전체를 바꾸므로 `cause`·`analysisId`를 빼면 빈 값이 됩니다.
  삭제는 표시만 하고 행은 남기며, 지운 기록은 목록·상세에 나오지 않습니다.
- 제출하면 제출 당시 내용이 사본(`report_submission`)으로 저장되고, 대응 건 상태가 `SUBMITTED`로 바뀝니다.
- 수정·삭제·제출은 상세에서 받은 `version`을 보냅니다. 409 `VERSION_CONFLICT`면 상세를 다시 불러옵니다. 남의 기록이거나 품질 담당자면 403입니다.
- 목록의 `q`는 제목 검색, 기간은 작성 시각 기준 `[from, to)`, 최신 순입니다. 수정·삭제·제출 버튼은 `status`와 `authorId`(본인인지)로 표시합니다.
- 상세의 `reviews`는 제출·검토 이력입니다(제출 순서):
  `[{submittedVersion, submittedAt, decision, comment, reviewerId, reviewerName, reviewedAt}]`.
  검토 대기면 `decision`부터 `null`, 제출한 적 없으면 `[]`입니다. 반려 사유는 마지막 `REJECT` 항목의 `comment`입니다.

### 보고 검토 (품질 담당자)

| API                                  | 하는 일        | 요청                                               | 응답                       |
|--------------------------------------|----------------|----------------------------------------------------|----------------------------|
| `POST /api/v1/responses/{id}/review` | 승인 또는 반려 | `{version, decision: APPROVE \| REJECT, comment?}` | 200 `{response, incident}` |

- 승인: 조치 기록 `APPROVED`, 대응 건 `REVIEWED`. 반려: 둘 다 `REJECTED`, 생산 담당자가 같은 기록을 고쳐 다시 제출합니다.
- 반려는 `comment`(사유)가 필수입니다. 없으면 400 `fieldErrors: comment`. 승인은 의견 없이도 됩니다.
- `SUBMITTED`인 기록만 검토할 수 있고(아니면 409 `STATE_CONFLICT`), `version`이 다르면 409 `VERSION_CONFLICT`입니다. 생산 담당자는 403입니다.
- 검토 결과는 제출 사본에 남아 상세의 `reviews`로 볼 수 있습니다. 보고 승인은 설비 재가동이나 제품 사용 승인과 별개입니다.

### 제품 품질 (로그인 필요)

| API                                         | 하는 일                    | 요청                                                       | 응답                                                      |
|---------------------------------------------|----------------------------|------------------------------------------------------------|-----------------------------------------------------------|
| `GET /api/v1/products`                      | 제품 목록                  | Query `from, to, machineId, productId, status, page, size` | 200 `{items, total}`                                      |
| `GET /api/v1/products/{id}`                 | 제품 상세                  | 없음                                                       | 200 `{product, runs, alerts, inspections, qualityEvents}` |
| `POST /api/v1/products/{id}/hold`           | 보류 (품질 담당자)         | `{version, reason}`                                        | 200 제품                                                  |
| `POST /api/v1/products/{id}/inspections`    | 모의 외부 검사 기록 (품질) | `{version, result: PASS \| FAIL \| INCONCLUSIVE, note}`    | 201 `{inspection, product}`                               |
| `POST /api/v1/products/{id}/disposition`    | 사용 승인·폐기 (품질)      | `{version, decision: APPROVE \| SCRAP, reason}`            | 200 제품                                                  |
| `GET /api/v1/alerts/{id}/related-products`  | 영향 제품 후보             | Query `from, to, page, size`                               | 200 `{items, page, size, total}`                          |
| `POST /api/v1/alerts/{id}/related-products` | 영향 제품 연결·보류 (품질) | `{version, productIds, reason}`                            | 200 `{incident, heldProductIds}`                          |

- 제품: `{id, machineId, status, leftResult, rightResult, holdReason, createdAt, version}`. 제품 id는 원래 값(`P-001`)입니다.
  `leftResult`·`rightResult`는 좌우 체결 결과(OK/NOK, 아직 없으면 `null`), `holdReason`은 HOLD일 때 가장 최근 보류 사유입니다.
- 상태: `WAITING`(좌우 대기) / `READY`(좌우 완료·정상) → `HOLD`(보류) → `APPROVED`(사용 승인) / `SCRAPPED`(폐기).
  승인·폐기된 제품은 바꿀 수 없습니다(409). 모든 변경은 상세의 `qualityEvents`에 남습니다.
- 보류: `WAITING`·`READY` → `HOLD`. 이미 `HOLD`면 사유만 추가됩니다.
- 검사: `HOLD` 제품만 기록하고, `PASS`는 좌우 체결이 모두 있어야 합니다. 상태는 `HOLD` 그대로이고 `version`만 올라갑니다.
  실제 물리 검사가 아니라 외부에서 한 것으로 가정한 검사 결과와 근거를 남기는 것입니다.
- 사용 승인: 좌우 완료 + (`READY` 또는 `HOLD` + 최신 검사 `PASS`). 폐기: `HOLD` + 최신 검사 `FAIL`.
  검사 전이거나 `INCONCLUSIVE`면 보류가 유지됩니다(409). NOK·SPC 이상으로 자동 폐기하지 않습니다.
- 목록은 시험 가동 제품을 빼고, 기간은 제품 생성 시각 기준 `[from, to)`, 최신 순입니다. `productId`는 일부만 넣어도 찾습니다.
- 영향 제품 후보: 같은 설비에서 기간 안에 정규 생산 체결 작업이 있는 제품 + 이 대응 건에 이미 연결된 제품입니다. 항목에 `linked`·`linkReason`이
  붙습니다. 기간 기본값은 `related-runs`와 같고, 첫 체결 시각 순입니다. 후보일 뿐 불량 확정이 아닙니다.
- 연결·보류의 `version`은 **대응 건**의 version이며, 성공하면 대응 건 version이 올라갑니다. `WAITING`·`READY`만 `HOLD`가 되고(`heldProductIds`),
  이미 보류·승인·폐기된 제품은 연결만 합니다. 다른 설비·시험 가동·없는 제품이 섞이면 400(`fieldErrors: productIds`), 종료된 대응 건은 409입니다.
- 변경 API는 상세에서 받은 `version`을 보냅니다. 409 `VERSION_CONFLICT`면 다시 불러옵니다. 생산 담당자는 403입니다.

### 생산 지속 판단·대응 종료 (품질 담당자)

| API                                            | 하는 일             | 요청                | 응답             |
|------------------------------------------------|---------------------|---------------------|------------------|
| `POST /api/v1/alerts/{id}/continue-production` | 생산 지속 판단 기록 | `{version, reason}` | 200 `{incident}` |
| `POST /api/v1/alerts/{id}/close`               | 대응 건 종료        | `{version, reason}` | 200 `{incident}` |

- 생산 지속 판단: 이상 경보에도 생산을 계속하기로 한 근거를 남깁니다. 설비가 실제 가동 중(`RUNNING`)일 때만 되고, 대응 건 상태와 제품 보류는 바뀌지 않습니다.
- 종료는 아래가 모두 끝나야 합니다. 빠진 것이 있으면 409 `STATE_CONFLICT`이고, 무엇이 남았는지 `message`로 알려 줍니다.
    1. 조치 보고가 승인됨 (대응 건 `REVIEWED`)
    2. 시험 가동 통과(`test_session`의 `PASSED`) 또는 생산 지속 판단이 있음. **마지막 경보(`lastAt`) 이후 것만** 인정하므로, 새 경보가 오면 다시 시험하거나 판단해야 합니다.
    3. 연결된 제품 중 보류(`HOLD`)인 것이 없음
- 종료하면 `CLOSED`가 되고 종료 시각·종료자·사유가 남습니다. 이후 경보는 새 대응 건으로 묶입니다.
- 둘 다 `reason`이 필수이고 성공하면 대응 건 `version`이 올라갑니다. 409 `VERSION_CONFLICT`(다른 사람이 먼저 바꿨거나 종료 직전에 새 경보가 붙음)면
  상세를 다시 불러옵니다. 생산 담당자는 403입니다.

### AI 분석 (로그인 필요)

| API                         | 하는 일                    | 요청                                                        | 응답                 |
|-----------------------------|----------------------------|-------------------------------------------------------------|----------------------|
| `POST /api/v1/analyses`     | AI 분석 요청 (생산 담당자) | `{machineId, alertId?, position: L \| R, limit?, question}` | 200 분석 상세        |
| `GET /api/v1/analyses`      | 분석 목록                  | Query `machineId, alertId, page, size`                      | 200 `{items, total}` |
| `GET /api/v1/analyses/{id}` | 분석 상세                  | 없음                                                        | 200 분석 상세        |

- 분석 상세: `{id, machineId, alertId, position, limit, question, status, summary, candidates, checks, evidence, limitations, errorCode,
  requesterId, requesterName, createdAt, completedAt, context}`. 요청 직후 응답과 상세 조회가 같은 모양입니다.
- 서버가 DB에서 근거를 모아 AI에게 보냅니다: 설비·위치의 최근 정규 생산 작업 `limit`건(기본 50, 1~100)의 최종 토크·회전각·체결 시간, SPC 기준과
  이상 건수, 단계별 평균, 경보, 같은 설비의 승인된 조치 기록 3건. 실험 원본의 숨은 원인 라벨은 보내지 않습니다. 보낸 근거는 `context`로 볼 수 있습니다.
- `summary`·`candidates`(원인 후보)·`checks`(권장 점검)·`limitations`(한계)는 AI 답이고, `evidence`(지표별 기준 평균·최근 평균·이상 건수)는
  서버가 계산한 값입니다. AI 답은 참고용이며 원인을 확정하지 않습니다. 설비를 자동으로 제어하지 않습니다.
- 응답까지 최대 30초 걸릴 수 있습니다. AI가 실패하면 504 `AI_TIMEOUT` 또는 502 `AI_UPSTREAM`으로 응답하고, 기록은 `FAILED`로 남습니다(목록에 보임).
  이때는 AI 없이 조치 기록을 작성하면 됩니다.
- `alertId`는 같은 설비의 대응 건만 됩니다(아니면 400 `fieldErrors: alertId`). 종료된 대응 건은 409, 품질 담당자는 403입니다.
- 목록은 최신 요청 순이고 `summary`까지만 줍니다. 원인 후보·근거는 상세에서 봅니다.
- 로컬에서 쓰려면 `.env`의 `GMS_KEY`에 **본인이 발급받은 키**를 넣습니다. `local` 프로필은 `.env`를 읽습니다(키가 없어도 서버는 켜지고, AI 요청만 502).

### 품질 통계 (로그인 필요)

| API                      | 하는 일          | 요청                                             | 응답                                                                                     |
|--------------------------|------------------|--------------------------------------------------|------------------------------------------------------------------------------------------|
| `GET /api/v1/statistics` | 기간·설비별 집계 | Query `from, to, machineId, bucket: HOUR \| DAY` | 200 `{from, to, machineId, bucket, runCounts, productCounts, spcCounts, alerts, series}` |

- 정규 생산만 셉니다(시험 가동 제외). 기간은 `[from, to)`, 한국 시간(KST) 기준입니다. 비우면 최근 7일(오늘 0시 − 6일 ~ 지금), `bucket`은 `DAY`입니다.
- `runCounts {total, ok, nok, nokRate}`: 작업 끝난 시각 기준. `nokRate = nok / total`.
- `productCounts {total, waiting, ready, hold, approved, scrapped, decided, scrapRate}`: 제품 생성 시각 기준, 상태는 **지금 상태**.
  `decided = approved + scrapped`(판정이 끝난 제품), `scrapRate = scrapped / decided`.
- `spcCounts {total, normal, abnormal, notEvaluated, abnormalRate}`: 작업별 SPC 판정. 미평가는 분모에서 빼고 따로 셉니다
  (`abnormal / (normal + abnormal)`).
- `alerts {total, nok, spc, notEvaluated}`: 경보 시각 기준, 유형별 개별 경보 수.
- 비율은 소수 4자리(0.125 = 12.5%)이고, **분모가 0이면 `null`**입니다(0%와 구분).
- `series[{start, runTotal, runNok, nokRate, spcAbnormal, alertTotal}]`: 구간별 추이. 작업이 없는 구간도 0으로 채워 빠짐없이 줍니다.
  `HOUR`는 7일, `DAY`는 92일까지 조회할 수 있습니다(넘으면 400 `fieldErrors: bucket`). `bucket`은 대문자만 됩니다.
- 시작이 끝보다 늦거나 같으면 400 `fieldErrors: from`. 주소에 시각을 넣을 때 `+`는 `%2B`로 씁니다.

### 환경변수

| 이름                    | 설명                                                        | 로컬 기본값    |
|-------------------------|-------------------------------------------------------------|----------------|
| `JWT_SECRET`            | 토큰 서명 비밀키(32바이트 이상). **서버에서는 반드시 설정** | 개발용 값      |
| `REFRESH_COOKIE_SECURE` | 리프레시 쿠키를 HTTPS에서만 전송. 서버(HTTPS)는 `true`      | `false`        |
| `GMS_KEY`               | GMS(AI) 키. 각자 발급, **커밋 금지**                        | 없음           |
| `GMS_BASE_URL`          | GMS 주소(OpenAI 호환, `/v1`까지)                            | SSAFY GMS      |
| `GMS_MODEL`             | AI 모델                                                     | `gpt-4.1-mini` |

## 패키지 구조

```
com.lineye.lineye_be
├── global      공통 (error, response, config)
├── member      회원·인증        ┐
├── alert       경보·대응 건     │
├── product     제품 품질        │ B
├── report      조치 기록·보고   │
├── ai          AI 분석         │
├── statistics  품질 통계        ┘
├── ingest      설비 수집        ┐
├── machine     설비·제어        │
├── tightening  체결 이력        │ A
├── spc         SPC             │
└── trial       시험 가동        ┘
```

- 도메인 안은 `controller / service / mapper / dto` 로 나눕니다.
- MyBatis XML은 `src/main/resources/mapper/{도메인}/XxxMapper.xml`

## 주의

- `.env`는 커밋하지 않습니다. 실제 비밀번호·API 키·`JWT_SECRET`은 코드나 yaml에 쓰지 않습니다.
- dev에 merge된 Flyway 파일(V1, V2 ...)은 수정하지 않고, 변경은 새 버전 파일로 추가합니다.
