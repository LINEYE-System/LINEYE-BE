INSERT INTO member (login_id, password_hash, name, role, active)
    VALUES ('prod01', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '생산담당1', 'PRODUCTION', true),
           ('prod02', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '생산담당2', 'PRODUCTION', true),
           ('quality01', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '품질담당1', 'QUALITY',
            true) AS new
ON DUPLICATE KEY
    UPDATE password_hash = new.password_hash,
           name          = new.name,
           role          = new.role,
           active        = new.active;

-- ===== 이상 대응(B2) 확인용 데이터 =====
-- 설비 수집(A00)이 생기기 전까지 화면·API를 확인하기 위한 local 전용 데이터
-- 설비 순번(sequence)은 실제 수집과 겹치지 않게 900001부터 쓴다

-- 제품: 경보가 난 제품은 HOLD, 정상 제품은 READY
INSERT INTO product (id, machine_id, status)
    VALUES ('P-SEED-001', 'M01', 'HOLD'),
           ('P-SEED-002', 'M01', 'HOLD'),
           ('P-SEED-003', 'M01', 'READY'),
           ('P-SEED-004', 'M01', 'HOLD'),
           ('P-SEED-005', 'M02', 'HOLD'),
           ('P-SEED-006', 'M02', 'READY'),
           ('P-SEED-007', 'M03', 'HOLD') AS new
ON DUPLICATE KEY
    UPDATE status = new.status;

-- 체결 작업 (eventId = runId)
INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                            started_at, ended_at, result, final_torque_nm, final_angle_deg, total_time_sec,
                            spc_status, payload_hash)
    VALUES
        -- M01: 12-17 종료된 대응 건의 NOK
        ('00000000-0000-4000-8000-000000000001', 'M01', 'P-SEED-004', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-17 14:00:00+09:00', '2026-12-17 14:00:02+09:00', 'NOK', 1.210, 95.0, 1.90, 'NORMAL', 'seed'),
        -- M01: 12-18 정상 제품
        ('00000000-0000-4000-8000-000000000002', 'M01', 'P-SEED-003', 900002, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:00:00+09:00', '2026-12-18 09:00:02+09:00', 'OK', 1.402, 110.0, 1.80, 'NORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000003', 'M01', 'P-SEED-003', 900003, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:00:05+09:00', '2026-12-18 09:00:07+09:00', 'OK', 1.405, 111.0, 1.79, 'NORMAL', 'seed'),
        -- M01: 12-18 NOK (미접수 대응 건)
        ('00000000-0000-4000-8000-000000000004', 'M01', 'P-SEED-001', 900004, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:10:00+09:00', '2026-12-18 09:10:02+09:00', 'NOK', 1.220, 96.0, 1.92, 'NORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000005', 'M01', 'P-SEED-001', 900005, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:10:05+09:00', '2026-12-18 09:10:07+09:00', 'OK', 1.404, 109.5, 1.81, 'NORMAL', 'seed'),
        -- M01: 12-18 SPC 이상 (같은 대응 건에 반복 경보)
        ('00000000-0000-4000-8000-000000000006', 'M01', 'P-SEED-002', 900006, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:25:00+09:00', '2026-12-18 09:25:02+09:00', 'OK', 1.406, 110.0, 2.34, 'ABNORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000007', 'M01', 'P-SEED-002', 900007, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 09:25:05+09:00', '2026-12-18 09:25:07+09:00', 'OK', 1.403, 110.5, 1.82, 'NORMAL', 'seed'),
        -- M02: 정상 제품, SPC 이상 (접수된 대응 건)
        ('00000000-0000-4000-8000-000000000008', 'M02', 'P-SEED-006', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 10:00:00+09:00', '2026-12-18 10:00:02+09:00', 'OK', 1.401, 110.0, 1.80, 'NORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000009', 'M02', 'P-SEED-006', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 10:00:05+09:00', '2026-12-18 10:00:07+09:00', 'OK', 1.400, 110.2, 1.81, 'NORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000010', 'M02', 'P-SEED-005', 900003, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 10:05:00+09:00', '2026-12-18 10:05:02+09:00', 'OK', 1.403, 110.1, 1.80, 'NORMAL', 'seed'),
        ('00000000-0000-4000-8000-000000000011', 'M02', 'P-SEED-005', 900004, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 10:05:05+09:00', '2026-12-18 10:05:07+09:00', 'OK', 1.452, 110.4, 1.81, 'ABNORMAL', 'seed'),
        -- M03: 전체 시간 결측으로 평가 불가 (접수된 대응 건)
        ('00000000-0000-4000-8000-000000000012', 'M03', 'P-SEED-007', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 11:00:00+09:00', '2026-12-18 11:00:02+09:00', 'OK', 1.405, 110.0, NULL, 'NOT_EVALUATED', 'seed'),
        ('00000000-0000-4000-8000-000000000013', 'M03', 'P-SEED-007', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
         '2026-12-18 11:00:05+09:00', '2026-12-18 11:00:07+09:00', 'OK', 1.404, 110.3, 1.80, 'NORMAL', 'seed') AS new
ON DUPLICATE KEY
    UPDATE result          = new.result,
           final_torque_nm = new.final_torque_nm,
           final_angle_deg = new.final_angle_deg,
           total_time_sec  = new.total_time_sec,
           spc_status      = new.spc_status;

-- 대응 건: 1 종료(M01, 12-17) / 2 미접수(M01) / 3 접수(M02, prod01) / 4 접수(M03, prod02)
-- 설비마다 끝나지 않은 대응 건은 1개만 둘 수 있다 (uq_incident_open)
INSERT INTO incident (id, machine_id, status, assignee_id, first_at, last_at,
                      closed_at, closed_by, close_reason, version)
    VALUES (1, 'M01', 'CLOSED', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-17 14:00:02+09:00', '2026-12-17 14:00:02+09:00',
            '2026-12-17 17:00:00+09:00', (SELECT id FROM member WHERE login_id = 'quality01'),
            '조치 승인, 보류 제품 처리 완료', 3),
           (2, 'M01', 'NEW', NULL,
            '2026-12-18 09:10:02+09:00', '2026-12-18 09:25:02+09:00', NULL, NULL, NULL, 0),
           (3, 'M02', 'IN_PROGRESS', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-18 10:05:07+09:00', '2026-12-18 10:05:07+09:00', NULL, NULL, NULL, 1),
           (4, 'M03', 'IN_PROGRESS', (SELECT id FROM member WHERE login_id = 'prod02'),
            '2026-12-18 11:00:02+09:00', '2026-12-18 11:00:02+09:00', NULL, NULL, NULL, 1) AS new
ON DUPLICATE KEY
    UPDATE machine_id   = new.machine_id,
           status       = new.status,
           assignee_id  = new.assignee_id,
           first_at     = new.first_at,
           last_at      = new.last_at,
           closed_at    = new.closed_at,
           closed_by    = new.closed_by,
           close_reason = new.close_reason,
           version      = new.version;

-- 개별 경보 (대응 건 2에는 NOK·SPC 경보 2개가 묶여 있다)
INSERT INTO alert (id, incident_id, run_id, type, metrics, occurred_at)
    VALUES (1, 1, '00000000-0000-4000-8000-000000000001', 'NOK', JSON_ARRAY(), '2026-12-17 14:00:02+09:00'),
           (2, 2, '00000000-0000-4000-8000-000000000004', 'NOK', JSON_ARRAY(), '2026-12-18 09:10:02+09:00'),
           (3, 2, '00000000-0000-4000-8000-000000000006', 'SPC', JSON_ARRAY('TOTAL_TIME'), '2026-12-18 09:25:02+09:00'),
           (4, 3, '00000000-0000-4000-8000-000000000011', 'SPC', JSON_ARRAY('FINAL_TORQUE'),
            '2026-12-18 10:05:07+09:00'),
           (5, 4, '00000000-0000-4000-8000-000000000012', 'NOT_EVALUATED', JSON_ARRAY('TOTAL_TIME'),
            '2026-12-18 11:00:02+09:00') AS new
ON DUPLICATE KEY
    UPDATE incident_id = new.incident_id,
           metrics     = new.metrics,
           occurred_at = new.occurred_at;

-- 대응 건에 연결된(자동 보류된) 제품
INSERT INTO incident_product (incident_id, product_id, reason)
    VALUES (1, 'P-SEED-004', '자동 보류: NOK'),
           (2, 'P-SEED-001', '자동 보류: NOK'),
           (2, 'P-SEED-002', '자동 보류: SPC 이상'),
           (3, 'P-SEED-005', '자동 보류: SPC 이상'),
           (4, 'P-SEED-007', '자동 보류: SPC 평가 불가') AS new
ON DUPLICATE KEY
    UPDATE reason = new.reason;

-- ===== 조치 기록(B2 ②) 확인용 데이터 =====
-- 대응 건 5 제출됨(M04, prod01) / 6 반려됨(M05, prod01) 을 추가한다
INSERT INTO product (id, machine_id, status)
    VALUES ('P-SEED-008', 'M04', 'HOLD'),
           ('P-SEED-009', 'M05', 'HOLD') AS new
ON DUPLICATE KEY
    UPDATE status = new.status;

INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                            started_at, ended_at, result, final_torque_nm, final_angle_deg, total_time_sec,
                            spc_status, payload_hash)
    VALUES ('00000000-0000-4000-8000-000000000014', 'M04', 'P-SEED-008', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-19 09:00:00+09:00', '2026-12-19 09:00:02+09:00', 'NOK', 1.215, 95.5, 1.91, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000015', 'M04', 'P-SEED-008', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-19 09:00:05+09:00', '2026-12-19 09:00:07+09:00', 'OK', 1.404, 110.1, 1.80, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000016', 'M05', 'P-SEED-009', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-19 10:00:00+09:00', '2026-12-19 10:00:02+09:00', 'OK', 1.405, 110.0, 2.36, 'ABNORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000017', 'M05', 'P-SEED-009', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-19 10:00:05+09:00', '2026-12-19 10:00:07+09:00', 'OK', 1.403, 110.2, 1.81, 'NORMAL', 'seed') AS new
ON DUPLICATE KEY
    UPDATE result          = new.result,
           final_torque_nm = new.final_torque_nm,
           final_angle_deg = new.final_angle_deg,
           total_time_sec  = new.total_time_sec,
           spc_status      = new.spc_status;

-- version: 접수 +1, 제출 +1, (반려 +1)
INSERT INTO incident (id, machine_id, status, assignee_id, first_at, last_at,
                      closed_at, closed_by, close_reason, version)
    VALUES (5, 'M04', 'SUBMITTED', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-19 09:00:02+09:00', '2026-12-19 09:00:02+09:00', NULL, NULL, NULL, 2),
           (6, 'M05', 'REJECTED', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-19 10:00:02+09:00', '2026-12-19 10:00:02+09:00', NULL, NULL, NULL, 3) AS new
ON DUPLICATE KEY
    UPDATE machine_id   = new.machine_id,
           status       = new.status,
           assignee_id  = new.assignee_id,
           first_at     = new.first_at,
           last_at      = new.last_at,
           closed_at    = new.closed_at,
           closed_by    = new.closed_by,
           close_reason = new.close_reason,
           version      = new.version;

INSERT INTO alert (id, incident_id, run_id, type, metrics, occurred_at)
    VALUES (6, 5, '00000000-0000-4000-8000-000000000014', 'NOK', JSON_ARRAY(), '2026-12-19 09:00:02+09:00'),
           (7, 6, '00000000-0000-4000-8000-000000000016', 'SPC', JSON_ARRAY('TOTAL_TIME'),
            '2026-12-19 10:00:02+09:00') AS new
ON DUPLICATE KEY
    UPDATE incident_id = new.incident_id,
           metrics     = new.metrics,
           occurred_at = new.occurred_at;

INSERT INTO incident_product (incident_id, product_id, reason)
    VALUES (5, 'P-SEED-008', '자동 보류: NOK'),
           (6, 'P-SEED-009', '자동 보류: SPC 이상') AS new
ON DUPLICATE KEY
    UPDATE reason = new.reason;

-- 조치 기록: 1 승인(대응 건 1) / 2 작성 중(대응 건 4, prod02) / 3 제출됨(대응 건 5) / 4 반려됨(대응 건 6)
-- 대응 건 3(prod01)은 기록이 없어서 새로 작성해 볼 수 있다
INSERT INTO response_record (id, incident_id, author_id, analysis_id, title, inspection_note, cause, action_note,
                             status, created_at, updated_at, deleted_at, version)
    VALUES (1, 1, (SELECT id FROM member WHERE login_id = 'prod01'), NULL,
            '1호기 체결 실패 점검', '좌측 비트 마모 확인', '비트 마모', '비트 교체 후 시험 체결 정상',
            'APPROVED', '2026-12-17 15:00:00+09:00', '2026-12-17 16:30:00+09:00', NULL, 2),
           (2, 4, (SELECT id FROM member WHERE login_id = 'prod02'), NULL,
            '3호기 체결 시간 결측 점검', '설비 로그 확인 중', NULL, '센서 연결 상태 점검 예정',
            'DRAFT', '2026-12-18 11:30:00+09:00', '2026-12-18 11:30:00+09:00', NULL, 0),
           (3, 5, (SELECT id FROM member WHERE login_id = 'prod01'), NULL,
            '4호기 체결 실패 점검', '좌측 나사 공급 불량 확인', '나사 공급 걸림', '공급 장치 청소 후 정상 확인',
            'SUBMITTED', '2026-12-19 09:20:00+09:00', '2026-12-19 09:40:00+09:00', NULL, 1),
           (4, 6, (SELECT id FROM member WHERE login_id = 'prod01'), NULL,
            '5호기 체결 시간 증가 점검', '체결 속도 설정 비교', NULL, '설정값 재입력',
            'REJECTED', '2026-12-19 10:20:00+09:00', '2026-12-19 11:00:00+09:00', NULL, 2) AS new
ON DUPLICATE KEY
    UPDATE incident_id     = new.incident_id,
           author_id       = new.author_id,
           analysis_id     = new.analysis_id,
           title           = new.title,
           inspection_note = new.inspection_note,
           cause           = new.cause,
           action_note     = new.action_note,
           status          = new.status,
           created_at      = new.created_at,
           updated_at      = new.updated_at,
           deleted_at      = new.deleted_at,
           version         = new.version;

-- 제출 이력: 제출 당시 내용(snapshot)과 제출 후 version. 검토 전이면 reviewed_* 가 비어 있다
INSERT INTO report_submission (id, response_id, submitted_by, submitted_version, snapshot, submitted_at,
                               reviewed_by, decision, comment, reviewed_at)
    VALUES (1, 1, (SELECT id FROM member WHERE login_id = 'prod01'), 1,
            JSON_OBJECT('alertId', '1', 'title', '1호기 체결 실패 점검', 'inspectionNote', '좌측 비트 마모 확인',
                        'cause', '비트 마모', 'actionNote', '비트 교체 후 시험 체결 정상', 'analysisId', NULL,
                        'authorId', (SELECT CAST(id AS CHAR) FROM member WHERE login_id = 'prod01'),
                        'authorName', '생산담당1'),
            '2026-12-17 15:30:00+09:00', (SELECT id FROM member WHERE login_id = 'quality01'), 'APPROVE',
            '점검 내용 확인', '2026-12-17 16:30:00+09:00'),
           (2, 3, (SELECT id FROM member WHERE login_id = 'prod01'), 1,
            JSON_OBJECT('alertId', '5', 'title', '4호기 체결 실패 점검', 'inspectionNote', '좌측 나사 공급 불량 확인',
                        'cause', '나사 공급 걸림', 'actionNote', '공급 장치 청소 후 정상 확인', 'analysisId', NULL,
                        'authorId', (SELECT CAST(id AS CHAR) FROM member WHERE login_id = 'prod01'),
                        'authorName', '생산담당1'),
            '2026-12-19 09:40:00+09:00', NULL, NULL, NULL, NULL),
           (3, 4, (SELECT id FROM member WHERE login_id = 'prod01'), 1,
            JSON_OBJECT('alertId', '6', 'title', '5호기 체결 시간 증가 점검', 'inspectionNote', '체결 속도 설정 비교',
                        'cause', NULL, 'actionNote', '설정값 재입력', 'analysisId', NULL,
                        'authorId', (SELECT CAST(id AS CHAR) FROM member WHERE login_id = 'prod01'),
                        'authorName', '생산담당1'),
            '2026-12-19 10:30:00+09:00', (SELECT id FROM member WHERE login_id = 'quality01'), 'REJECT',
            '원인 근거를 보완해 주세요.', '2026-12-19 11:00:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE response_id       = new.response_id,
           submitted_by      = new.submitted_by,
           submitted_version = new.submitted_version,
           snapshot          = new.snapshot,
           submitted_at      = new.submitted_at,
           reviewed_by       = new.reviewed_by,
           decision          = new.decision,
           comment           = new.comment,
           reviewed_at       = new.reviewed_at;

-- ===== 제품 품질관리(B3 ②) 확인용 데이터 =====
-- 제품의 최종 상태·버전·생성 시각을 여기서 한 번에 맞춘다 (위 블록의 상태를 덮어씀)
-- version은 사람이 바꾼 횟수(검사·승인·폐기), 생성 시각은 첫 체결 작업 시각
INSERT INTO product (id, machine_id, status, created_at, version)
    VALUES ('P-SEED-001', 'M01', 'HOLD', '2026-12-18 09:10:00+09:00', 0),
           ('P-SEED-002', 'M01', 'HOLD', '2026-12-18 09:25:00+09:00', 0),
           ('P-SEED-003', 'M01', 'READY', '2026-12-18 09:00:00+09:00', 0),
           ('P-SEED-004', 'M01', 'SCRAPPED', '2026-12-17 14:00:00+09:00', 2), -- 검사 FAIL 후 폐기 (종료된 대응 건 1)
           ('P-SEED-005', 'M02', 'HOLD', '2026-12-18 10:05:00+09:00', 0),
           ('P-SEED-006', 'M02', 'READY', '2026-12-18 10:00:00+09:00', 0),
           ('P-SEED-007', 'M03', 'HOLD', '2026-12-18 11:00:00+09:00', 1),     -- 검사 PASS → 승인 가능
           ('P-SEED-008', 'M04', 'HOLD', '2026-12-19 09:00:00+09:00', 1),     -- 검사 FAIL → 폐기 가능
           ('P-SEED-009', 'M05', 'HOLD', '2026-12-19 10:00:00+09:00', 1),     -- 검사 INCONCLUSIVE → 승인·폐기 불가
           ('P-SEED-010', 'M02', 'WAITING', '2026-12-18 10:10:00+09:00', 0),  -- 왼쪽만 체결, 대응 건 3의 영향 후보
           ('P-SEED-011', 'M01', 'APPROVED', '2026-12-17 13:00:00+09:00', 1) AS new
ON DUPLICATE KEY
    UPDATE status     = new.status,
           created_at = new.created_at,
           version    = new.version;

INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                            started_at, ended_at, result, final_torque_nm, final_angle_deg, total_time_sec,
                            spc_status, payload_hash)
    VALUES ('00000000-0000-4000-8000-000000000018', 'M02', 'P-SEED-010', 900005, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-18 10:10:00+09:00', '2026-12-18 10:10:02+09:00', 'OK', 1.402, 110.1, 1.80, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000019', 'M01', 'P-SEED-011', 899998, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-17 13:00:00+09:00', '2026-12-17 13:00:02+09:00', 'OK', 1.403, 110.0, 1.80, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000020', 'M01', 'P-SEED-011', 899999, 'R', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-17 13:00:05+09:00', '2026-12-17 13:00:07+09:00', 'OK', 1.404, 110.3, 1.81, 'NORMAL', 'seed') AS new
ON DUPLICATE KEY
    UPDATE result          = new.result,
           final_torque_nm = new.final_torque_nm,
           final_angle_deg = new.final_angle_deg,
           total_time_sec  = new.total_time_sec,
           spc_status      = new.spc_status;

-- 모의 외부 검사 (품질 담당자 quality01)
INSERT INTO inspection (id, product_id, inspector_id, result, note, inspected_at)
    VALUES (1, 'P-SEED-004', (SELECT id FROM member WHERE login_id = 'quality01'), 'FAIL',
            '외부 모의 검사: 체결 토크 부족 확인', '2026-12-17 16:00:00+09:00'),
           (2, 'P-SEED-007', (SELECT id FROM member WHERE login_id = 'quality01'), 'PASS',
            '외부 모의 검사: 체결 상태 양호', '2026-12-18 13:00:00+09:00'),
           (3, 'P-SEED-008', (SELECT id FROM member WHERE login_id = 'quality01'), 'FAIL',
            '외부 모의 검사: 나사 들뜸 확인', '2026-12-19 12:00:00+09:00'),
           (4, 'P-SEED-009', (SELECT id FROM member WHERE login_id = 'quality01'), 'INCONCLUSIVE',
            '외부 모의 검사: 판단 근거 부족, 재검사 필요', '2026-12-19 12:30:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE product_id   = new.product_id,
           inspector_id = new.inspector_id,
           result       = new.result,
           note         = new.note,
           inspected_at = new.inspected_at;

-- 품질 이벤트 (제품 상태 변경 이력). 자동 처리(AUTO_HOLD·READY)는 actor 없음
INSERT INTO quality_event (id, product_id, actor_id, incident_id, inspection_id, event_type,
                           from_status, to_status, reason, occurred_at)
    VALUES (1, 'P-SEED-001', NULL, 2, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: NOK', '2026-12-18 09:10:02+09:00'),
           (2, 'P-SEED-002', NULL, 2, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: SPC 이상',
            '2026-12-18 09:25:02+09:00'),
           (3, 'P-SEED-003', NULL, NULL, NULL, 'READY', 'WAITING', 'READY', '좌우 체결 완료·정상', '2026-12-18 09:00:07+09:00'),
           (4, 'P-SEED-004', NULL, 1, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: NOK', '2026-12-17 14:00:02+09:00'),
           (5, 'P-SEED-004', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 1, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 체결 토크 부족 확인', '2026-12-17 16:00:00+09:00'),
           (6, 'P-SEED-004', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, NULL, 'SCRAP',
            'HOLD', 'SCRAPPED', '검사 부적합으로 폐기', '2026-12-17 16:30:00+09:00'),
           (7, 'P-SEED-005', NULL, 3, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: SPC 이상',
            '2026-12-18 10:05:07+09:00'),
           (8, 'P-SEED-006', NULL, NULL, NULL, 'READY', 'WAITING', 'READY', '좌우 체결 완료·정상', '2026-12-18 10:00:07+09:00'),
           (9, 'P-SEED-007', NULL, 4, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: SPC 평가 불가',
            '2026-12-18 11:00:02+09:00'),
           (10, 'P-SEED-007', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 2, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 체결 상태 양호', '2026-12-18 13:00:00+09:00'),
           (11, 'P-SEED-008', NULL, 5, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: NOK', '2026-12-19 09:00:02+09:00'),
           (12, 'P-SEED-008', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 3, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 나사 들뜸 확인', '2026-12-19 12:00:00+09:00'),
           (13, 'P-SEED-009', NULL, 6, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: SPC 이상',
            '2026-12-19 10:00:02+09:00'),
           (14, 'P-SEED-009', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 4, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 판단 근거 부족, 재검사 필요', '2026-12-19 12:30:00+09:00'),
           (15, 'P-SEED-011', NULL, NULL, NULL, 'READY', 'WAITING', 'READY', '좌우 체결 완료·정상',
            '2026-12-17 13:00:07+09:00'),
           (16, 'P-SEED-011', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, NULL, 'APPROVE',
            'READY', 'APPROVED', '좌우 체결 정상, 사용 승인', '2026-12-17 13:30:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE product_id    = new.product_id,
           actor_id      = new.actor_id,
           incident_id   = new.incident_id,
           inspection_id = new.inspection_id,
           event_type    = new.event_type,
           from_status   = new.from_status,
           to_status     = new.to_status,
           reason        = new.reason,
           occurred_at   = new.occurred_at;

-- ===== 이상 대응 종료(B5) 확인용 데이터 =====
-- 대응 건 7: 보고 승인 + 시험 통과(M06), 보류 제품 P-SEED-012가 남아서 아직 종료할 수 없다
-- 대응 건 8: 보고 승인 + 제품 처리 끝(M07, 가동 중), 생산 지속 판단이 없어서 아직 종료할 수 없다
-- 화면에서 직접 만든 데이터와 겹치지 않게 자동 발급 id를 쓰는 표는 101부터 쓴다
UPDATE machine
SET reported_state = CASE id WHEN 'M07' THEN 'RUNNING' ELSE 'FAULT_STOPPED' END,
    reported_at    = '2026-12-20 15:00:00+09:00'
WHERE id IN ('M06', 'M07');

INSERT INTO product (id, machine_id, status, created_at, version)
    VALUES ('P-SEED-012', 'M06', 'HOLD', '2026-12-20 10:00:00+09:00', 1), -- 검사 PASS → 승인하면 종료 가능
           ('P-SEED-013', 'M07', 'SCRAPPED', '2026-12-20 11:00:00+09:00', 2) AS new
ON DUPLICATE KEY
    UPDATE status     = new.status,
           created_at = new.created_at,
           version    = new.version;

INSERT INTO tightening_run (event_id, machine_id, product_id, sequence, position, mode, program_key,
                            started_at, ended_at, result, final_torque_nm, final_angle_deg, total_time_sec,
                            spc_status, payload_hash)
    VALUES ('00000000-0000-4000-8000-000000000021', 'M06', 'P-SEED-012', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-20 10:00:00+09:00', '2026-12-20 10:00:02+09:00', 'OK', 1.404, 110.1, 2.35, 'ABNORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000022', 'M06', 'P-SEED-012', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-20 10:00:05+09:00', '2026-12-20 10:00:07+09:00', 'OK', 1.403, 110.2, 1.80, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000023', 'M07', 'P-SEED-013', 900001, 'L', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-20 11:00:00+09:00', '2026-12-20 11:00:02+09:00', 'NOK', 1.218, 95.2, 1.90, 'NORMAL', 'seed'),
           ('00000000-0000-4000-8000-000000000024', 'M07', 'P-SEED-013', 900002, 'R', 'PRODUCTION', 'S04_STANDARD',
            '2026-12-20 11:00:05+09:00', '2026-12-20 11:00:07+09:00', 'OK', 1.405, 110.0, 1.81, 'NORMAL', 'seed') AS new
ON DUPLICATE KEY
    UPDATE result          = new.result,
           final_torque_nm = new.final_torque_nm,
           final_angle_deg = new.final_angle_deg,
           total_time_sec  = new.total_time_sec,
           spc_status      = new.spc_status;

-- version: 접수 +1, 제출 +1, 승인 +1
INSERT INTO incident (id, machine_id, status, assignee_id, first_at, last_at,
                      closed_at, closed_by, close_reason, version)
    VALUES (7, 'M06', 'REVIEWED', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-20 10:00:02+09:00', '2026-12-20 10:00:02+09:00', NULL, NULL, NULL, 3),
           (8, 'M07', 'REVIEWED', (SELECT id FROM member WHERE login_id = 'prod01'),
            '2026-12-20 11:00:02+09:00', '2026-12-20 11:00:02+09:00', NULL, NULL, NULL, 3) AS new
ON DUPLICATE KEY
    UPDATE machine_id   = new.machine_id,
           status       = new.status,
           assignee_id  = new.assignee_id,
           first_at     = new.first_at,
           last_at      = new.last_at,
           closed_at    = new.closed_at,
           closed_by    = new.closed_by,
           close_reason = new.close_reason,
           version      = new.version;

INSERT INTO alert (id, incident_id, run_id, type, metrics, occurred_at)
    VALUES (8, 7, '00000000-0000-4000-8000-000000000021', 'SPC', JSON_ARRAY('TOTAL_TIME'),
            '2026-12-20 10:00:02+09:00'),
           (9, 8, '00000000-0000-4000-8000-000000000023', 'NOK', JSON_ARRAY(), '2026-12-20 11:00:02+09:00') AS new
ON DUPLICATE KEY
    UPDATE incident_id = new.incident_id,
           metrics     = new.metrics,
           occurred_at = new.occurred_at;

INSERT INTO incident_product (incident_id, product_id, reason)
    VALUES (7, 'P-SEED-012', '자동 보류: SPC 이상'),
           (8, 'P-SEED-013', '자동 보류: NOK') AS new
ON DUPLICATE KEY
    UPDATE reason = new.reason;

INSERT INTO response_record (id, incident_id, author_id, analysis_id, title, inspection_note, cause, action_note,
                             status, created_at, updated_at, deleted_at, version)
    VALUES (101, 7, (SELECT id FROM member WHERE login_id = 'prod01'), NULL,
            '6호기 체결 시간 증가 점검', '체결 속도 설정이 표준보다 낮음', '속도 설정 변경', '표준 속도로 재설정',
            'APPROVED', '2026-12-20 10:20:00+09:00', '2026-12-20 11:30:00+09:00', NULL, 2),
           (102, 8, (SELECT id FROM member WHERE login_id = 'prod01'), NULL,
            '7호기 체결 실패 점검', '나사 1개 불량 확인, 설비 이상 없음', '나사 자재 불량', '불량 나사 제거',
            'APPROVED', '2026-12-20 11:20:00+09:00', '2026-12-20 12:30:00+09:00', NULL, 2) AS new
ON DUPLICATE KEY
    UPDATE incident_id     = new.incident_id,
           title           = new.title,
           inspection_note = new.inspection_note,
           cause           = new.cause,
           action_note     = new.action_note,
           status          = new.status,
           updated_at      = new.updated_at,
           deleted_at      = new.deleted_at,
           version         = new.version;

-- snapshot은 위 조치 기록에서 만든다 (A35 제출과 같은 모양)
INSERT INTO report_submission (id, response_id, submitted_by, submitted_version, snapshot, submitted_at,
                               reviewed_by, decision, comment, reviewed_at)
SELECT *
FROM (SELECT r.id,
             r.id                                                                                         AS response_id,
             r.author_id                                                                                  AS submitted_by,
             1                                                                                            AS submitted_version,
             JSON_OBJECT('alertId', CAST(r.incident_id AS CHAR), 'title', r.title,
                         'inspectionNote', r.inspection_note, 'cause', r.cause, 'actionNote', r.action_note,
                         'analysisId', NULL, 'authorId', CAST(r.author_id AS CHAR), 'authorName', m.name) AS snapshot,
             r.created_at + INTERVAL 10 MINUTE                                                            AS submitted_at,
             (SELECT id FROM member WHERE login_id = 'quality01')                                         AS reviewed_by,
             'APPROVE'                                                                                    AS decision,
             '점검 내용 확인'                                                                                   AS comment,
             r.updated_at                                                                                 AS reviewed_at
      FROM response_record r
               JOIN member m ON m.id = r.author_id
      WHERE r.id IN (101, 102)) AS src
ON DUPLICATE KEY
    UPDATE snapshot     = src.snapshot,
           submitted_at = src.submitted_at,
           reviewed_by  = src.reviewed_by,
           decision     = src.decision,
           comment      = src.comment,
           reviewed_at  = src.reviewed_at;

INSERT INTO inspection (id, product_id, inspector_id, result, note, inspected_at)
    VALUES (101, 'P-SEED-012', (SELECT id FROM member WHERE login_id = 'quality01'), 'PASS',
            '외부 모의 검사: 체결 상태 양호', '2026-12-20 13:00:00+09:00'),
           (102, 'P-SEED-013', (SELECT id FROM member WHERE login_id = 'quality01'), 'FAIL',
            '외부 모의 검사: 체결 토크 부족 확인', '2026-12-20 13:10:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE product_id   = new.product_id,
           result       = new.result,
           note         = new.note,
           inspected_at = new.inspected_at;

INSERT INTO quality_event (id, product_id, actor_id, incident_id, inspection_id, event_type,
                           from_status, to_status, reason, occurred_at)
    VALUES (101, 'P-SEED-012', NULL, 7, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: SPC 이상',
            '2026-12-20 10:00:02+09:00'),
           (102, 'P-SEED-012', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 101, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 체결 상태 양호', '2026-12-20 13:00:00+09:00'),
           (103, 'P-SEED-013', NULL, 8, NULL, 'AUTO_HOLD', 'WAITING', 'HOLD', '자동 보류: NOK',
            '2026-12-20 11:00:02+09:00'),
           (104, 'P-SEED-013', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, 102, 'INSPECT',
            'HOLD', 'HOLD', '외부 모의 검사: 체결 토크 부족 확인', '2026-12-20 13:10:00+09:00'),
           (105, 'P-SEED-013', (SELECT id FROM member WHERE login_id = 'quality01'), NULL, NULL, 'SCRAP',
            'HOLD', 'SCRAPPED', '검사 부적합으로 폐기', '2026-12-20 13:20:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE product_id    = new.product_id,
           actor_id      = new.actor_id,
           incident_id   = new.incident_id,
           inspection_id = new.inspection_id,
           event_type    = new.event_type,
           from_status   = new.from_status,
           to_status     = new.to_status,
           reason        = new.reason,
           occurred_at   = new.occurred_at;

-- 시험 가동 결과: 통과 1건 (시험 체결 작업 10건은 넣지 않은 가상 기록)
INSERT INTO test_session (id, machine_id, incident_id, requested_by, status, target_count,
                          started_at, ended_at, stop_confirmed, created_at)
    VALUES (101, 'M06', 7, (SELECT id FROM member WHERE login_id = 'quality01'), 'PASSED', 10,
            '2026-12-20 14:00:00+09:00', '2026-12-20 14:05:00+09:00', true, '2026-12-20 13:59:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE status         = new.status,
           started_at     = new.started_at,
           ended_at       = new.ended_at,
           stop_confirmed = new.stop_confirmed;

-- ===== AI 분석(B4) 확인용 데이터 =====
-- AI에게 줄 근거(단계별 측정값, SPC 기준선·판정)와 분석 기록 예시
-- SPC 기준선·판정은 A의 SPC 기능이 생기기 전까지 쓰는 가상 값이다 (정상 기준 표본 200개라고 가정)

-- 단계별 측정값: 시드 체결 작업마다 4단계. 최종 단계(4)는 작업의 최종값·판정과 같고,
-- 단계 시간은 전체 시간을 비율로 나눈다 (전체 시간이 없으면 단계 시간도 없음)
INSERT INTO tightening_step (run_id, step_no, name, result, torque_nm, angle_deg, time_sec)
SELECT *
FROM (SELECT r.event_id                                                       AS run_id,
             s.step_no,
             s.name,
             CASE WHEN s.step_no = 4 THEN r.result ELSE 'OK' END              AS result,
             CASE WHEN s.step_no = 4 THEN r.final_torque_nm ELSE s.torque END AS torque_nm,
             CASE WHEN s.step_no = 4 THEN r.final_angle_deg ELSE s.angle END  AS angle_deg,
             ROUND(r.total_time_sec * s.ratio, 3)                             AS time_sec
      FROM tightening_run r
               JOIN (SELECT 1 AS step_no, 'Finding' AS name, 0.130 AS torque, 101.00 AS angle, 0.06 AS ratio
                     UNION ALL
                     SELECT 2, 'Thread forming', 0.507, 1401.50, 0.43
                     UNION ALL
                     SELECT 3, 'Pre-tightening', 1.104, 192.25, 0.12
                     UNION ALL
                     SELECT 4, 'Tightening', NULL, NULL, 0.39) s
      WHERE r.payload_hash = 'seed') AS src
ON DUPLICATE KEY
    UPDATE name      = src.name,
           result    = src.result,
           torque_nm = src.torque_nm,
           angle_deg = src.angle_deg,
           time_sec  = src.time_sec;

-- SPC 기준선: 프로그램 S04_STANDARD, 좌우 같은 값. UCL/LCL = CL ± 2.66 × MR평균, MR UCL = 3.267 × MR평균
INSERT INTO spc_baseline (id, program_key, position, metric, version, sample_count, center_line, mr_mean,
                          i_ucl, i_lcl, mr_ucl, sample_manifest, created_at)
    VALUES (1, 'S04_STANDARD', 'L', 'FINAL_TORQUE', 1, 200, 1.404000, 0.007500, 1.423950, 1.384050, 0.024503,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00'),
           (2, 'S04_STANDARD', 'L', 'FINAL_ANGLE', 1, 200, 110.200000, 0.600000, 111.796000, 108.604000, 1.960200,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00'),
           (3, 'S04_STANDARD', 'L', 'TOTAL_TIME', 1, 200, 1.805000, 0.012000, 1.836920, 1.773080, 0.039204,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00'),
           (4, 'S04_STANDARD', 'R', 'FINAL_TORQUE', 1, 200, 1.404000, 0.007500, 1.423950, 1.384050, 0.024503,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00'),
           (5, 'S04_STANDARD', 'R', 'FINAL_ANGLE', 1, 200, 110.200000, 0.600000, 111.796000, 108.604000, 1.960200,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00'),
           (6, 'S04_STANDARD', 'R', 'TOTAL_TIME', 1, 200, 1.805000, 0.012000, 1.836920, 1.773080, 0.039204,
            'seed: 정상 기준 표본 200개(가상)', '2026-12-15 09:00:00+09:00') AS new
ON DUPLICATE KEY
    UPDATE sample_count    = new.sample_count,
           center_line     = new.center_line,
           mr_mean         = new.mr_mean,
           i_ucl           = new.i_ucl,
           i_lcl           = new.i_lcl,
           mr_ucl          = new.mr_ucl,
           sample_manifest = new.sample_manifest;

-- SPC 판정: 장비 판정이 OK인 시드 작업만 (NOK 작업은 평가하지 않는 가상 규칙)
-- MR은 같은 설비·위치에서 바로 앞 OK 작업과의 차이. 앞 작업이 없거나 값이 없으면 평가 불가
INSERT INTO spc_evaluation (run_id, metric, baseline_id, value, mr_value, i_signal, mr_signal, reason)
SELECT *
FROM (SELECT v.run_id,
             v.metric,
             b.id                                                 AS baseline_id,
             v.value,
             ABS(v.value - v.prev_value)                          AS mr_value,
             CASE
                 WHEN v.value IS NULL THEN 'NOT_EVALUATED'
                 WHEN v.value > b.i_ucl OR v.value < b.i_lcl THEN 'ABNORMAL'
                 ELSE 'NORMAL' END                                AS i_signal,
             CASE
                 WHEN v.value IS NULL OR v.prev_value IS NULL THEN 'NOT_EVALUATED'
                 WHEN ABS(v.value - v.prev_value) > b.mr_ucl THEN 'ABNORMAL'
                 ELSE 'NORMAL' END                                AS mr_signal,
             CASE
                 WHEN v.value IS NULL THEN '측정값 결측'
                 WHEN v.prev_value IS NULL THEN 'MR: 앞 작업 없음' END AS reason
      FROM (SELECT r.event_id                                                                     AS run_id,
                   r.position,
                   m.metric,
                   CASE m.metric
                       WHEN 'FINAL_TORQUE' THEN r.final_torque_nm
                       WHEN 'FINAL_ANGLE' THEN r.final_angle_deg
                       ELSE r.total_time_sec END                                                  AS value,
                   LAG(CASE m.metric
                           WHEN 'FINAL_TORQUE' THEN r.final_torque_nm
                           WHEN 'FINAL_ANGLE' THEN r.final_angle_deg
                           ELSE r.total_time_sec END)
                       OVER (PARTITION BY r.machine_id, r.position, m.metric ORDER BY r.sequence) AS prev_value
            FROM tightening_run r
                     JOIN (SELECT 'FINAL_TORQUE' AS metric
                           UNION ALL
                           SELECT 'FINAL_ANGLE'
                           UNION ALL
                           SELECT 'TOTAL_TIME') m
            WHERE r.payload_hash = 'seed'
              AND r.result = 'OK') v
               JOIN spc_baseline b
                    ON b.program_key = 'S04_STANDARD' AND b.position = v.position AND b.metric = v.metric
                        AND b.version = 1) AS src
ON DUPLICATE KEY
    UPDATE baseline_id = src.baseline_id,
           value       = src.value,
           mr_value    = src.mr_value,
           i_signal    = src.i_signal,
           mr_signal   = src.mr_signal,
           reason      = src.reason;

-- AI 분석 기록: 1 성공(대응 건 3, M02 오른쪽) / 2 실패(대응 건 4, 시간 초과) / 3 성공(대응 건 없이 M01 왼쪽)
-- context_snapshot = 서버가 AI에게 보낸 근거, response = AI 답 + 서버가 계산한 evidence
INSERT INTO ai_analysis (id, machine_id, incident_id, requester_id, position, sample_limit, question,
                         context_snapshot, status, response, error_code, created_at, completed_at)
    VALUES (1, 'M02', 3, (SELECT id FROM member WHERE login_id = 'prod01'), 'R', 50,
            '2호기 오른쪽 최종 토크가 기준보다 높게 나온 이유는?',
            '{
              "machineId": "M02",
              "position": "R",
              "limit": 50,
              "incidentId": "3",
              "runCount": 2,
              "metrics": [
                {
                  "metric": "FINAL_TORQUE",
                  "unit": "Nm",
                  "baseline": {
                    "cl": 1.404,
                    "ucl": 1.42395,
                    "lcl": 1.38405,
                    "mrUcl": 0.024503
                  },
                  "recent": {
                    "count": 2,
                    "missing": 0,
                    "mean": 1.426,
                    "min": 1.4,
                    "max": 1.452,
                    "iAbnormal": 1,
                    "mrAbnormal": 1
                  }
                },
                {
                  "metric": "FINAL_ANGLE",
                  "unit": "deg",
                  "baseline": {
                    "cl": 110.2,
                    "ucl": 111.796,
                    "lcl": 108.604,
                    "mrUcl": 1.9602
                  },
                  "recent": {
                    "count": 2,
                    "missing": 0,
                    "mean": 110.3,
                    "min": 110.2,
                    "max": 110.4,
                    "iAbnormal": 0,
                    "mrAbnormal": 0
                  }
                },
                {
                  "metric": "TOTAL_TIME",
                  "unit": "s",
                  "baseline": {
                    "cl": 1.805,
                    "ucl": 1.83692,
                    "lcl": 1.77308,
                    "mrUcl": 0.039204
                  },
                  "recent": {
                    "count": 2,
                    "missing": 0,
                    "mean": 1.81,
                    "min": 1.81,
                    "max": 1.81,
                    "iAbnormal": 0,
                    "mrAbnormal": 0
                  }
                }
              ],
              "steps": [],
              "runs": [],
              "alerts": [
                {
                  "type": "SPC",
                  "metrics": [
                    "FINAL_TORQUE"
                  ],
                  "occurredAt": "2026-12-18T10:05:07+09:00"
                }
              ],
              "history": []
            }',
            'SUCCESS',
            '{
              "summary": "최근 오른쪽 체결 1건의 최종 토크(1.452 Nm)가 관리 상한(1.424 Nm)을 넘었습니다. 회전각·체결 시간은 기준 안에 있어 토크만 튄 경우입니다.",
              "candidates": [
                "체결 비트·소켓 마모나 이물로 마찰이 커졌을 가능성",
                "해당 제품 나사·부품 편차 가능성",
                "토크 센서 일시 오차 가능성"
              ],
              "checks": [
                "비트·소켓 상태와 이물 확인",
                "같은 로트 나사로 시험 체결 몇 건 비교",
                "토크 센서 영점·교정 이력 확인"
              ],
              "evidence": [
                {
                  "metric": "FINAL_TORQUE",
                  "baselineMean": 1.404,
                  "recentMean": 1.426,
                  "note": "관리 상한 초과 1건, MR 이상 1건"
                },
                {
                  "metric": "FINAL_ANGLE",
                  "baselineMean": 110.2,
                  "recentMean": 110.3,
                  "note": "기준 안"
                },
                {
                  "metric": "TOTAL_TIME",
                  "baselineMean": 1.805,
                  "recentMean": 1.81,
                  "note": "기준 안"
                }
              ],
              "limitations": [
                "최근 작업이 2건뿐이라 경향을 판단하기 어렵습니다.",
                "원인을 확정하지 않습니다. 점검 결과로 확인해 주세요."
              ]
            }',
            NULL, '2026-12-18 10:30:00+09:00', '2026-12-18 10:30:08+09:00'),
           (2, 'M03', 4, (SELECT id FROM member WHERE login_id = 'prod02'), 'L', 50,
            '3호기 왼쪽 체결 시간이 측정되지 않은 이유는?',
            '{
              "machineId": "M03",
              "position": "L",
              "limit": 50,
              "incidentId": "4",
              "runCount": 1,
              "metrics": [],
              "steps": [],
              "runs": [],
              "alerts": [
                {
                  "type": "NOT_EVALUATED",
                  "metrics": [
                    "TOTAL_TIME"
                  ],
                  "occurredAt": "2026-12-18T11:00:02+09:00"
                }
              ],
              "history": []
            }',
            'FAILED', NULL, 'AI_TIMEOUT', '2026-12-18 11:20:00+09:00', '2026-12-18 11:20:30+09:00'),
           (3, 'M01', NULL, (SELECT id FROM member WHERE login_id = 'prod01'), 'L', 50,
            '1호기 왼쪽 체결 시간이 길어진 원인은?',
            '{
              "machineId": "M01",
              "position": "L",
              "limit": 50,
              "incidentId": null,
              "runCount": 3,
              "metrics": [
                {
                  "metric": "TOTAL_TIME",
                  "unit": "s",
                  "baseline": {
                    "cl": 1.805,
                    "ucl": 1.83692,
                    "lcl": 1.77308,
                    "mrUcl": 0.039204
                  },
                  "recent": {
                    "count": 3,
                    "missing": 0,
                    "mean": 1.98,
                    "min": 1.8,
                    "max": 2.34,
                    "iAbnormal": 1,
                    "mrAbnormal": 1
                  }
                }
              ],
              "steps": [],
              "runs": [],
              "alerts": [],
              "history": [
                {
                  "title": "1호기 체결 실패 점검",
                  "cause": "비트 마모",
                  "actionNote": "비트 교체 후 시험 체결 정상"
                }
              ]
            }',
            'SUCCESS',
            '{
              "summary": "왼쪽 체결 1건의 전체 체결 시간(2.34 s)이 관리 상한(1.837 s)을 크게 넘었습니다. 최종 토크·회전각은 정상이라 체결 속도나 나사 진입 단계가 늦어졌을 가능성이 큽니다.",
              "candidates": [
                "체결 속도 설정 변경 가능성",
                "나사 공급·진입(Thread forming) 단계 지연 가능성",
                "비트 마모(같은 설비 과거 조치 이력)"
              ],
              "checks": [
                "표준 프로그램과 현재 속도 설정 비교",
                "단계별 시간 중 Thread forming 시간 확인",
                "비트 마모 상태 확인"
              ],
              "evidence": [
                {
                  "metric": "TOTAL_TIME",
                  "baselineMean": 1.805,
                  "recentMean": 1.98,
                  "note": "관리 상한 초과 1건, MR 이상 1건"
                }
              ],
              "limitations": [
                "최근 작업이 3건뿐입니다.",
                "원인을 확정하지 않습니다."
              ]
            }',
            NULL, '2026-12-18 09:40:00+09:00', '2026-12-18 09:40:09+09:00') AS new
ON DUPLICATE KEY
    UPDATE machine_id       = new.machine_id,
           incident_id      = new.incident_id,
           requester_id     = new.requester_id,
           position         = new.position,
           sample_limit     = new.sample_limit,
           question         = new.question,
           context_snapshot = new.context_snapshot,
           status           = new.status,
           response         = new.response,
           error_code       = new.error_code,
           created_at       = new.created_at,
           completed_at     = new.completed_at;