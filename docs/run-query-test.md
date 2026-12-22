# 체결 결과 조회 API 검증

- 검증일: 2026-12-23 (KST)
- 작업 브랜치: `feat/34-run-query`
- 대상 API: `GET /api/v1/runs`
- 인증: 로그인한 사용자의 JWT (`Authorization: Bearer {accessToken}`)

## 자동 테스트

실행 명령:

```powershell
.\mvnw.cmd test
```

전체 221개 테스트 통과: 실패 0, 오류 0, 건너뜀 0.
신규 `RunControllerTest`의 25개 테스트에 포함된 검증:

- 생산·품질 담당자 조회 및 M01/M02 결과 분리
- 수집 API로 저장한 결과 조회, 동일 이벤트 재전송 시 목록 중복 없음
- 측정값·식별자·시각 반환 및 결측 측정값의 `null` 유지
- 최신 체결 종료 시각순 정렬, 동일 시각은 작업 ID 내림차순 정렬
- 페이지별 결과와 전체 건수, 범위를 벗어난 페이지의 빈 목록
- 페이지 기본값·최대 크기 및 큰 페이지 번호의 오버플로 방지
- 종료 시각 기준 `[from, to)` 기간 검색
- 제품 ID·작업 ID·위치·판정·SPC 조건 검색
- 기본 PRODUCTION 조회 및 TEST 별도 조회
- 잘못된 검색 조건·시각·페이지 형식은 400
- JWT 없는 요청 및 설비 API Key만 사용한 요청은 401

자동 테스트는 Testcontainers의 별도 MySQL에서 실행했다.
실행 로그: `target/run-query-test-run.log` (Git 제외).

## 로컬 M01 데이터 조회

기존 8080 백엔드는 유지하고, 새 코드로 127.0.0.1:18080에 임시 서버를 실행했다.
로컬 DB에 저장된 M01의 PRODUCTION 기록을 사용자 로그인 후 조회하고 DB 집계와 비교했다.
체결 결과의 신규 생산이나 재전송은 수행하지 않았다.

```http
GET /api/v1/runs?machineId=M01&page=0&size=20
Authorization: Bearer {accessToken}
```

| 항목 | 확인 결과 |
|------|-----------|
| HTTP 응답 | 200 |
| DB의 M01 PRODUCTION 건수 | 71 |
| 응답 total | 71 |
| 첫 페이지 항목 수 | 20 |
| 첫 페이지 설비·모드 | 모두 M01 / PRODUCTION |
| 최신 작업 ID | `24bcf954-d790-40c0-abec-544c23cab95a` |
| 최신 순번·위치 | 900069 / R |
| 마지막 페이지 | page=3, 11건 |
| 다음 페이지 | page=4, 0건 (total은 71 유지) |
| 미인증 요청 | 401 |
| 임시 서버 | 검증 후 종료 |

검증 당시의 결과이며, 이후 생산이나 데이터 변경으로 조회 건수는 달라질 수 있다.

로컬 증거 파일 (Git 제외):

- `target/run-query-live-result.json`: 검증 결과 및 임시 서버 종료 여부
- `target/run-query-live-M01-response.json`: M01 첫 페이지 응답

## 프론트 연결

- 사용법과 응답 필드는 README의 체결 결과 목록 항목을 참고한다.
- 기존 8080 서버는 재시작해야 새 API가 반영된다.
- 프론트의 주기적 호출 및 화면 렌더링 자체는 이번 검증에 포함하지 않았다.
