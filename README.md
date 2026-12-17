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
./mvnw spring-boot:run        # Windows: .\mvnw spring-boot:run
```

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

### DB 초기화

```bash
docker compose down -v        # 볼륨까지 삭제 → 다음 서버 실행 시 Flyway가 테이블을 다시 생성
docker compose up -d
```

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

- `.env`는 커밋하지 않습니다. 실제 비밀번호·API 키는 코드나 yaml에 쓰지 않습니다.
- dev에 merge된 Flyway 파일(V1, V2 ...)은 수정하지 않고, 변경은 새 버전 파일로 추가합니다.