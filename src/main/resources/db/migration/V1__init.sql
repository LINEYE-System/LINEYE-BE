-- LINEYE | PostgreSQL 16 | API 상세개정(1) 기준 초기 DDL (검증 전)
-- 외부 API id는 문자열로 직렬화. runId=eventId 채택안.
-- program_key는 고정 설비 설정에서 해석하는 설계안(A00 요청에는 없음).
-- 이 파일은 신규 빈 DB용. 기존 DB migration 아님.
BEGIN;
CREATE TABLE member (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 login_id varchar(60) UNIQUE NOT NULL, password_hash text NOT NULL,
 name varchar(80) NOT NULL, role text NOT NULL DEFAULT 'PRODUCTION' CHECK(role IN ('PRODUCTION','QUALITY')),
 active boolean NOT NULL DEFAULT true, created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE source_run (
 source_run_id bigint PRIMARY KEY, workpiece_id text NOT NULL, position char(1) NOT NULL CHECK(position IN ('L','R')),
 class_value text NOT NULL, scenario_condition text NOT NULL, scenario_exception text, source_time timestamp,
 result text NOT NULL CHECK(result IN ('OK','NOK')), final_torque_nm numeric, final_angle_deg numeric,
 total_time_sec numeric CHECK(total_time_sec>=0), steps jsonb NOT NULL CHECK(jsonb_typeof(steps)='array'),
 split text NOT NULL CHECK(split IN ('REFERENCE','EVAL','EXCLUDED'))
);
CREATE TABLE machine (
 id varchar(20) PRIMARY KEY, name varchar(100) NOT NULL, program_key text NOT NULL DEFAULT 'S04_STANDARD',
 api_key_hash text, reported_state text NOT NULL DEFAULT 'STOPPED'
 CHECK(reported_state IN ('STOPPED','RUNNING','FAULT_STOPPED','TEST_RUNNING')),
 reported_at timestamptz, last_seen_at timestamptz, current_stage text, version integer NOT NULL DEFAULT 0
);
CREATE TABLE incident (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id),
 status text NOT NULL DEFAULT 'NEW' CHECK(status IN ('NEW','IN_PROGRESS','SUBMITTED','REVIEWED','REJECTED','CLOSED')),
 assignee_id bigint REFERENCES member(id), first_at timestamptz NOT NULL, last_at timestamptz NOT NULL,
 closed_at timestamptz, closed_by bigint REFERENCES member(id), close_reason text, version integer NOT NULL DEFAULT 0
);
CREATE UNIQUE INDEX uq_incident_open ON incident(machine_id) WHERE status <> 'CLOSED';
CREATE TABLE production_decision (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, incident_id bigint NOT NULL REFERENCES incident(id),
 actor_id bigint NOT NULL REFERENCES member(id), reason text NOT NULL, decided_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE test_session (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id),
 incident_id bigint NOT NULL REFERENCES incident(id), requested_by bigint NOT NULL REFERENCES member(id),
 status text NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','RUNNING','PASSED','FAILED','CANCELLED')),
 target_count integer NOT NULL DEFAULT 10 CHECK(target_count>0), started_at timestamptz, ended_at timestamptz,
 stop_confirmed boolean NOT NULL DEFAULT false, checks jsonb, before_after jsonb, created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(id,machine_id)
);
CREATE TABLE machine_command (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id),
 incident_id bigint REFERENCES incident(id), test_session_id bigint REFERENCES test_session(id),
 requested_by bigint NOT NULL REFERENCES member(id), command text NOT NULL CHECK(command IN ('START','STOP','TEST','RESUME')),
 status text NOT NULL DEFAULT 'PENDING' CHECK(status IN ('PENDING','APPLIED','FAILED','TIMED_OUT')),
 reason text NOT NULL, requested_version integer NOT NULL, requested_at timestamptz NOT NULL DEFAULT now(),
 ack_at timestamptz, reported_state text, failure_reason text, ack_hash text
);
CREATE UNIQUE INDEX uq_machine_pending ON machine_command(machine_id) WHERE status='PENDING';
CREATE TABLE product (
 id varchar(80) PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id),
 mode text NOT NULL DEFAULT 'PRODUCTION' CHECK(mode IN ('PRODUCTION','TEST')), test_session_id bigint REFERENCES test_session(id),
 status text NOT NULL DEFAULT 'WAITING' CHECK(status IN ('WAITING','READY','HOLD','APPROVED','SCRAPPED')),
 created_at timestamptz NOT NULL DEFAULT now(), version integer NOT NULL DEFAULT 0, UNIQUE(id,machine_id),
 CHECK((mode='TEST')=(test_session_id IS NOT NULL))
);
CREATE TABLE tightening_run (
 event_id uuid PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id), product_id varchar(80) NOT NULL,
 sequence bigint NOT NULL CHECK(sequence>0), position char(1) NOT NULL CHECK(position IN ('L','R')),
 mode text NOT NULL CHECK(mode IN ('PRODUCTION','TEST')), test_session_id bigint REFERENCES test_session(id),
 program_key text NOT NULL, started_at timestamptz NOT NULL, ended_at timestamptz NOT NULL CHECK(ended_at>=started_at),
 received_at timestamptz NOT NULL DEFAULT now(), result text NOT NULL CHECK(result IN ('OK','NOK')),
 final_torque_nm numeric, final_angle_deg numeric, total_time_sec numeric CHECK(total_time_sec>=0),
 spc_status text NOT NULL CHECK(spc_status IN ('NORMAL','ABNORMAL','NOT_EVALUATED')), payload_hash text NOT NULL,
 FOREIGN KEY(product_id,machine_id) REFERENCES product(id,machine_id),
 FOREIGN KEY(test_session_id,machine_id) REFERENCES test_session(id,machine_id),
 UNIQUE(machine_id,sequence), UNIQUE(product_id,position), CHECK((mode='TEST')=(test_session_id IS NOT NULL))
);
CREATE TABLE tightening_step (
 run_id uuid NOT NULL REFERENCES tightening_run(event_id), step_no integer NOT NULL CHECK(step_no BETWEEN 1 AND 4), name text NOT NULL,
 result text NOT NULL CHECK(result IN ('OK','NOK')), torque_nm numeric, angle_deg numeric, time_sec numeric CHECK(time_sec>=0),
 PRIMARY KEY(run_id,step_no)
);
CREATE TABLE spc_baseline (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, program_key text NOT NULL, position char(1) NOT NULL CHECK(position IN ('L','R')),
 metric text NOT NULL CHECK(metric IN ('FINAL_TORQUE','FINAL_ANGLE','TOTAL_TIME')), version integer NOT NULL,
 sample_count integer NOT NULL CHECK(sample_count>=2), center_line numeric NOT NULL, mr_mean numeric NOT NULL CHECK(mr_mean>0),
 i_ucl numeric NOT NULL, i_lcl numeric NOT NULL, mr_ucl numeric NOT NULL, sample_manifest text NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(), UNIQUE(program_key,position,metric,version), CHECK(i_lcl<=center_line AND center_line<=i_ucl)
);
CREATE TABLE spc_evaluation (
 run_id uuid NOT NULL REFERENCES tightening_run(event_id), metric text NOT NULL CHECK(metric IN ('FINAL_TORQUE','FINAL_ANGLE','TOTAL_TIME')),
 baseline_id bigint REFERENCES spc_baseline(id), value numeric, mr_value numeric CHECK(mr_value>=0),
 i_signal text NOT NULL CHECK(i_signal IN ('NORMAL','ABNORMAL','NOT_EVALUATED')),
 mr_signal text NOT NULL CHECK(mr_signal IN ('NORMAL','ABNORMAL','NOT_EVALUATED')), reason text, PRIMARY KEY(run_id,metric)
);
CREATE TABLE alert (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, incident_id bigint NOT NULL REFERENCES incident(id),
 run_id uuid NOT NULL REFERENCES tightening_run(event_id),
 type text NOT NULL CHECK(type IN ('NOK','SPC','NOT_EVALUATED')), metrics jsonb NOT NULL DEFAULT '[]' CHECK(jsonb_typeof(metrics)='array'),
 occurred_at timestamptz NOT NULL, UNIQUE(run_id,type)
);
CREATE TABLE incident_product (
 incident_id bigint NOT NULL REFERENCES incident(id), product_id varchar(80) NOT NULL REFERENCES product(id),
 reason text NOT NULL, linked_by bigint REFERENCES member(id), linked_at timestamptz NOT NULL DEFAULT now(), PRIMARY KEY(incident_id,product_id)
);
CREATE TABLE ai_analysis (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, machine_id varchar(20) NOT NULL REFERENCES machine(id), incident_id bigint REFERENCES incident(id),
 requester_id bigint NOT NULL REFERENCES member(id), position char(1) NOT NULL CHECK(position IN ('L','R')), sample_limit integer NOT NULL CHECK(sample_limit>0),
 question text NOT NULL, context_snapshot jsonb NOT NULL, status text NOT NULL CHECK(status IN ('PENDING','SUCCESS','FAILED')),
 response jsonb, error_code text, created_at timestamptz NOT NULL DEFAULT now(), completed_at timestamptz
);
CREATE TABLE response_record (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, incident_id bigint NOT NULL REFERENCES incident(id), author_id bigint NOT NULL REFERENCES member(id),
 analysis_id bigint REFERENCES ai_analysis(id), title varchar(200) NOT NULL, inspection_note text NOT NULL, cause text, action_note text NOT NULL,
 status text NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','SUBMITTED','APPROVED','REJECTED')),
 created_at timestamptz NOT NULL DEFAULT now(), updated_at timestamptz NOT NULL DEFAULT now(), deleted_at timestamptz, version integer NOT NULL DEFAULT 0
);
CREATE TABLE report_submission (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, response_id bigint NOT NULL REFERENCES response_record(id),
 submitted_by bigint NOT NULL REFERENCES member(id), submitted_version integer NOT NULL, snapshot jsonb NOT NULL,
 submitted_at timestamptz NOT NULL DEFAULT now(), reviewed_by bigint REFERENCES member(id),
 decision text CHECK(decision IN ('APPROVE','REJECT')), comment text, reviewed_at timestamptz,
 UNIQUE(response_id,submitted_version)
);
CREATE TABLE inspection (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, product_id varchar(80) NOT NULL REFERENCES product(id),
 inspector_id bigint NOT NULL REFERENCES member(id), result text NOT NULL CHECK(result IN ('PASS','FAIL','INCONCLUSIVE')),
 note text NOT NULL, inspected_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE quality_event (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, product_id varchar(80) NOT NULL REFERENCES product(id), actor_id bigint REFERENCES member(id),
 incident_id bigint REFERENCES incident(id), inspection_id bigint REFERENCES inspection(id),
 event_type text NOT NULL CHECK(event_type IN ('AUTO_HOLD','MANUAL_HOLD','READY','INSPECT','APPROVE','SCRAP')),
 from_status text, to_status text NOT NULL, reason text NOT NULL, occurred_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_run_machine_time ON tightening_run(machine_id,ended_at DESC);
CREATE INDEX idx_run_machine_pos_seq ON tightening_run(machine_id,position,mode,sequence);
CREATE INDEX idx_run_test ON tightening_run(test_session_id) WHERE mode='TEST';
CREATE INDEX idx_product_status_time ON product(mode,status,created_at DESC);
CREATE INDEX idx_alert_incident ON alert(incident_id,occurred_at DESC);
CREATE INDEX idx_response_incident ON response_record(incident_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_inspection_product ON inspection(product_id,inspected_at DESC,id DESC);
CREATE INDEX idx_quality_event_product ON quality_event(product_id,occurred_at DESC);
CREATE INDEX idx_ai_incident ON ai_analysis(incident_id,created_at DESC);
CREATE INDEX idx_command_machine ON machine_command(machine_id,requested_at DESC);
INSERT INTO machine(id,name) SELECT 'M'||lpad(n::text,2,'0'), n||'호기' FROM generate_series(1,8) AS n;
COMMIT;
-- Service transaction invariants (not expressible by single CHECK):
-- A00 same eventId+canonical payload hash => return existing result, no side effects.
-- A00 verify machine/product/mode/session match; atomically insert run/steps/SPC/alerts/product changes.
-- Lock per machine/order as needed; MR only adjacent valid comparable observations (position/program/mode/baseline).
-- A09/A10/A14-A16/A20-A21/A32/A35-A36/A40/A42 compare version and role/ownership.
-- TEST product handling and test alarms separate from regular production; do not open regular product hold from trial.
-- Approval rules, actual ACK/late ACK, timeout reconciliation, latest inspection and submission checks handled in service.
-- source_run raw labels restricted to preprocessing/simulator; AI receives aggregated reference evidence only.
-- Keys must be provisioned separately (never commit secrets); user sessions may be handled by Spring Security.
