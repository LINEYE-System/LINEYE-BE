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