# LINEYE-BE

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