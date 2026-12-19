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

### DB 초기화

```bash
docker compose down -v        # 볼륨까지 삭제 → 다음 서버 실행 시 Flyway가 테이블을 다시 생성
docker compose up -d
```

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

### 이상 대응 (로그인 필요)

| API                                    | 하는 일             | 요청                                                              | 응답                                                                                     |
|----------------------------------------|---------------------|-------------------------------------------------------------------|------------------------------------------------------------------------------------------|
| `GET /api/v1/alerts`                   | 대응 건 목록        | Query `from, to, machineId, type, status, assigneeId, page, size` | 200 `{items, page, size, total}`                                                         |
| `GET /api/v1/alerts/{id}`              | 대응 건 상세        | 없음                                                              | 200 `{incident, alerts, runs, relatedProductCount, responses, analyses, allowedActions}` |
| `POST /api/v1/alerts/{id}/claim`       | 접수 (생산 담당자)  | `{version}`                                                       | 200 `{incident}`                                                                         |
| `GET /api/v1/alerts/{id}/related-runs` | 영향 가능 작업 후보 | Query `from, to, page, size`                                      | 200 `{items, total}`                                                                     |

- `/alerts/{id}`의 id는 개별 경보가 아니라 **대응 건** id입니다. 같은 설비의 끝나지 않은 대응 건 하나에 경보가 여러 개 묶입니다.
- id는 숫자 문자열(`"2"`), `runId`는 UUID입니다. 시각은 `+09:00`이 붙은 ISO 8601이며, 주소에 직접 넣을 때 `+`는 `%2B`로 씁니다(axios `params`는 자동 변환).
- 목록 기간은 최근 경보 시각(`lastAt`) 기준 `[from, to)`이고 최근 순입니다. `type`은 `NOK`·`SPC`·`NOT_EVALUATED`, `status`는 `NEW`·
  `IN_PROGRESS`·`SUBMITTED`·`REVIEWED`·`REJECTED`·`CLOSED`입니다.
- 버튼은 `allowedActions`로 표시합니다: `CLAIM`(접수), `WRITE_RESPONSE`(조치 기록 작성). 서버는 요청 때 다시 검사합니다.
- 접수는 상세에서 받은 `incident.version`을 보냅니다. 409 `STATE_CONFLICT`(이미 접수됨) 또는 `VERSION_CONFLICT`(화면이 오래됨)를 받으면 상세를 다시 불러옵니다.
  품질 담당자는 403입니다.
- `related-runs`는 `from`을 비우면 최초 경보 시각, `to`를 비우면 종료 시각(끝나지 않았으면 지금)을 씁니다. 같은 설비의 정규 생산 작업만, 시간 순입니다. 후보일 뿐 불량 확정이 아닙니다.

### 환경변수

| 이름                    | 설명                                                        | 로컬 기본값 |
|-------------------------|-------------------------------------------------------------|-------------|
| `JWT_SECRET`            | 토큰 서명 비밀키(32바이트 이상). **서버에서는 반드시 설정** | 개발용 값   |
| `REFRESH_COOKIE_SECURE` | 리프레시 쿠키를 HTTPS에서만 전송. 서버(HTTPS)는 `true`      | `false`     |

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