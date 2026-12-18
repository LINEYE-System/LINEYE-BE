INSERT INTO member (login_id, password_hash, name, role, active)
VALUES ('prod01', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '생산담당1', 'PRODUCTION', true),
       ('prod02', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '생산담당2', 'PRODUCTION', true),
       ('quality01', '$2a$10$VQugK9J7sStkhWCkxhm0K.CkJf/4AFafAaM8.6mAnfIwVHogmXtuu', '품질담당1', 'QUALITY', true) AS new
ON DUPLICATE KEY
UPDATE
    password_hash = new.password_hash,
    name = new.name,
    role = new.role,
    active = new.active;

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
UPDATE
    status = new.status;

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
UPDATE
    result = new.result,
    final_torque_nm = new.final_torque_nm,
    final_angle_deg = new.final_angle_deg,
    total_time_sec = new.total_time_sec,
    spc_status = new.spc_status;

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
UPDATE
    machine_id = new.machine_id,
    status = new.status,
    assignee_id = new.assignee_id,
    first_at = new.first_at,
    last_at = new.last_at,
    closed_at = new.closed_at,
    closed_by = new.closed_by,
    close_reason = new.close_reason,
    version = new.version;

-- 개별 경보 (대응 건 2에는 NOK·SPC 경보 2개가 묶여 있다)
INSERT INTO alert (id, incident_id, run_id, type, metrics, occurred_at)
VALUES (1, 1, '00000000-0000-4000-8000-000000000001', 'NOK', JSON_ARRAY(), '2026-12-17 14:00:02+09:00'),
       (2, 2, '00000000-0000-4000-8000-000000000004', 'NOK', JSON_ARRAY(), '2026-12-18 09:10:02+09:00'),
       (3, 2, '00000000-0000-4000-8000-000000000006', 'SPC', JSON_ARRAY('TOTAL_TIME'), '2026-12-18 09:25:02+09:00'),
       (4, 3, '00000000-0000-4000-8000-000000000011', 'SPC', JSON_ARRAY('FINAL_TORQUE'), '2026-12-18 10:05:07+09:00'),
       (5, 4, '00000000-0000-4000-8000-000000000012', 'NOT_EVALUATED', JSON_ARRAY('TOTAL_TIME'),
        '2026-12-18 11:00:02+09:00') AS new
ON DUPLICATE KEY
UPDATE
    incident_id = new.incident_id,
    metrics = new.metrics,
    occurred_at = new.occurred_at;

-- 대응 건에 연결된(자동 보류된) 제품
INSERT INTO incident_product (incident_id, product_id, reason)
VALUES (1, 'P2000-SEED-004', '자동 보류: NOK'),
       (2, 'P-SEED-001', '자동 보류: NOK'),
       (2, 'P-SEED-002', '자동 보류: SPC 이상'),
       (3, 'P-SEED-005', '자동 보류: SPC 이상'),
       (4, 'P-SEED-007', '자동 보류: SPC 평가 불가') AS new
ON DUPLICATE KEY
UPDATE
    reason = new.reason;