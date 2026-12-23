-- 로컬 전용: 계정(member), 설비와 API 키(machine), SPC 기준값(spc_baseline)만 남기고 비운다
SET FOREIGN_KEY_CHECKS = 0;

TRUNCATE quality_event;
TRUNCATE inspection;
TRUNCATE report_submission;
TRUNCATE response_record;
TRUNCATE ai_analysis;
TRUNCATE incident_product;
TRUNCATE alert;
TRUNCATE spc_evaluation;
TRUNCATE tightening_step;
TRUNCATE tightening_run;
TRUNCATE product;
TRUNCATE production_decision;
TRUNCATE incident;

-- 번호를 이어 가야 설비 프로그램에 남은 예전 응답 기록과 겹치지 않는다
DELETE FROM machine_command;
DELETE FROM test_session;

UPDATE machine SET reported_state = 'STOPPED', reported_at = NULL, last_seen_at = NULL;

SET FOREIGN_KEY_CHECKS = 1;