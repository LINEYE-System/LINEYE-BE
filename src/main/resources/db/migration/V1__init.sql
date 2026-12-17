-- LINEYE | MySQL 8.4 | 초기 DDL
-- 외부 API id는 문자열로 직렬화. runId=eventId 채택안.
-- program_key는 고정 설비 설정에서 해석하는 설계안(A00 요청에는 없음).
-- 시각은 TIMESTAMP(6) 사용, DB 연결 시간대는 +09:00.
ALTER
DATABASE CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs;

CREATE TABLE member
(
    id            bigint AUTO_INCREMENT PRIMARY KEY,
    login_id      varchar(60)  NOT NULL UNIQUE,
    password_hash varchar(255) NOT NULL,
    name          varchar(80)  NOT NULL,
    role          varchar(20)  NOT NULL DEFAULT 'PRODUCTION' CHECK (role IN ('PRODUCTION', 'QUALITY')),
    active        boolean      NOT NULL DEFAULT true,
    created_at    timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6)
);

CREATE TABLE source_run
(
    source_run_id      bigint PRIMARY KEY,
    workpiece_id       varchar(100) NOT NULL,
    position           char(1)      NOT NULL CHECK (position IN ('L', 'R')),
    class_value        varchar(100) NOT NULL,
    scenario_condition varchar(255) NOT NULL,
    scenario_exception text,
    source_time        datetime(6),
    result             varchar(10)  NOT NULL CHECK (result IN ('OK', 'NOK')),
    final_torque_nm    decimal(18, 6),
    final_angle_deg    decimal(18, 6),
    total_time_sec     decimal(18, 6) CHECK (total_time_sec >= 0),
    steps              json         NOT NULL CHECK (json_type(steps) = 'ARRAY'),
    split              varchar(20)  NOT NULL CHECK (split IN ('REFERENCE', 'EVAL', 'EXCLUDED'))
);

CREATE TABLE machine
(
    id             varchar(20) PRIMARY KEY,
    name           varchar(100) NOT NULL,
    program_key    varchar(100) NOT NULL DEFAULT 'S04_STANDARD',
    api_key_hash   varchar(255),
    reported_state varchar(20)  NOT NULL DEFAULT 'STOPPED'
        CHECK (reported_state IN ('STOPPED', 'RUNNING', 'FAULT_STOPPED', 'TEST_RUNNING')),
    reported_at    timestamp(6) NULL,
    last_seen_at   timestamp(6) NULL,
    current_stage  varchar(100),
    version        int          NOT NULL DEFAULT 0
);

CREATE TABLE incident
(
    id           bigint AUTO_INCREMENT PRIMARY KEY,
    machine_id   varchar(20)  NOT NULL,
    status       varchar(20)  NOT NULL DEFAULT 'NEW'
        CHECK (status IN ('NEW', 'IN_PROGRESS', 'SUBMITTED', 'REVIEWED', 'REJECTED', 'CLOSED')),
    assignee_id  bigint,
    first_at     timestamp(6) NOT NULL,
    last_at      timestamp(6) NOT NULL,
    closed_at    timestamp(6) NULL,
    closed_by    bigint,
    close_reason text,
    version      int          NOT NULL DEFAULT 0,
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (assignee_id) REFERENCES member (id),
    FOREIGN KEY (closed_by) REFERENCES member (id)
);
-- 설비당 종료되지 않은 대응 건은 1개만 허용
CREATE UNIQUE INDEX uq_incident_open ON incident ((CASE WHEN status <> 'CLOSED' THEN machine_id END) );

CREATE TABLE production_decision
(
    id          bigint AUTO_INCREMENT PRIMARY KEY,
    incident_id bigint       NOT NULL,
    actor_id    bigint       NOT NULL,
    reason      text         NOT NULL,
    decided_at  timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (actor_id) REFERENCES member (id)
);

CREATE TABLE test_session
(
    id             bigint AUTO_INCREMENT PRIMARY KEY,
    machine_id     varchar(20)  NOT NULL,
    incident_id    bigint       NOT NULL,
    requested_by   bigint       NOT NULL,
    status         varchar(20)  NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'RUNNING', 'PASSED', 'FAILED', 'CANCELLED')),
    target_count   int          NOT NULL DEFAULT 10 CHECK (target_count > 0),
    started_at     timestamp(6) NULL,
    ended_at       timestamp(6) NULL,
    stop_confirmed boolean      NOT NULL DEFAULT false,
    checks         json,
    before_after   json,
    created_at     timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE (id, machine_id),
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (requested_by) REFERENCES member (id)
);

CREATE TABLE machine_command
(
    id                bigint AUTO_INCREMENT PRIMARY KEY,
    machine_id        varchar(20)  NOT NULL,
    incident_id       bigint,
    test_session_id   bigint,
    requested_by      bigint       NOT NULL,
    command           varchar(20)  NOT NULL CHECK (command IN ('START', 'STOP', 'TEST', 'RESUME')),
    status            varchar(20)  NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPLIED', 'FAILED', 'TIMED_OUT')),
    reason            text         NOT NULL,
    requested_version int          NOT NULL,
    requested_at      timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    ack_at            timestamp(6) NULL,
    reported_state    varchar(20),
    failure_reason    text,
    ack_hash          varchar(255),
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (test_session_id) REFERENCES test_session (id),
    FOREIGN KEY (requested_by) REFERENCES member (id)
);
-- 설비당 대기 중인 명령은 1개만 허용
CREATE UNIQUE INDEX uq_machine_pending ON machine_command ((CASE WHEN status = 'PENDING' THEN machine_id END) );

CREATE TABLE product
(
    id              varchar(80) PRIMARY KEY,
    machine_id      varchar(20)  NOT NULL,
    mode            varchar(20)  NOT NULL DEFAULT 'PRODUCTION' CHECK (mode IN ('PRODUCTION', 'TEST')),
    test_session_id bigint,
    status          varchar(20)  NOT NULL DEFAULT 'WAITING'
        CHECK (status IN ('WAITING', 'READY', 'HOLD', 'APPROVED', 'SCRAPPED')),
    created_at      timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    version         int          NOT NULL DEFAULT 0,
    UNIQUE (id, machine_id),
    CHECK ((mode = 'TEST') = (test_session_id IS NOT NULL)),
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (test_session_id) REFERENCES test_session (id)
);

CREATE TABLE tightening_run
(
    event_id        char(36) PRIMARY KEY,
    machine_id      varchar(20)  NOT NULL,
    product_id      varchar(80)  NOT NULL,
    sequence        bigint       NOT NULL CHECK (sequence > 0),
    position        char(1)      NOT NULL CHECK (position IN ('L', 'R')),
    mode            varchar(20)  NOT NULL CHECK (mode IN ('PRODUCTION', 'TEST')),
    test_session_id bigint,
    program_key     varchar(100) NOT NULL,
    started_at      timestamp(6) NOT NULL,
    ended_at        timestamp(6) NOT NULL,
    received_at     timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    result          varchar(10)  NOT NULL CHECK (result IN ('OK', 'NOK')),
    final_torque_nm decimal(18, 6),
    final_angle_deg decimal(18, 6),
    total_time_sec  decimal(18, 6) CHECK (total_time_sec >= 0),
    spc_status      varchar(20)  NOT NULL CHECK (spc_status IN ('NORMAL', 'ABNORMAL', 'NOT_EVALUATED')),
    payload_hash    varchar(255) NOT NULL,
    UNIQUE (machine_id, sequence),
    UNIQUE (product_id, position),
    CHECK (ended_at >= started_at),
    CHECK ((mode = 'TEST') = (test_session_id IS NOT NULL)),
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (test_session_id) REFERENCES test_session (id),
    FOREIGN KEY (product_id, machine_id) REFERENCES product (id, machine_id),
    FOREIGN KEY (test_session_id, machine_id) REFERENCES test_session (id, machine_id)
);

CREATE TABLE tightening_step
(
    run_id    char(36)     NOT NULL,
    step_no   int          NOT NULL CHECK (step_no BETWEEN 1 AND 4),
    name      varchar(100) NOT NULL,
    result    varchar(10)  NOT NULL CHECK (result IN ('OK', 'NOK')),
    torque_nm decimal(18, 6),
    angle_deg decimal(18, 6),
    time_sec  decimal(18, 6) CHECK (time_sec >= 0),
    PRIMARY KEY (run_id, step_no),
    FOREIGN KEY (run_id) REFERENCES tightening_run (event_id)
);

CREATE TABLE spc_baseline
(
    id              bigint AUTO_INCREMENT PRIMARY KEY,
    program_key     varchar(100)   NOT NULL,
    position        char(1)        NOT NULL CHECK (position IN ('L', 'R')),
    metric          varchar(20)    NOT NULL CHECK (metric IN ('FINAL_TORQUE', 'FINAL_ANGLE', 'TOTAL_TIME')),
    version         int            NOT NULL,
    sample_count    int            NOT NULL CHECK (sample_count >= 2),
    center_line     decimal(18, 6) NOT NULL,
    mr_mean         decimal(18, 6) NOT NULL CHECK (mr_mean > 0),
    i_ucl           decimal(18, 6) NOT NULL,
    i_lcl           decimal(18, 6) NOT NULL,
    mr_ucl          decimal(18, 6) NOT NULL,
    sample_manifest text           NOT NULL,
    created_at      timestamp(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    UNIQUE (program_key, position, metric, version),
    CHECK (i_lcl <= center_line AND center_line <= i_ucl)
);

CREATE TABLE spc_evaluation
(
    run_id      char(36)    NOT NULL,
    metric      varchar(20) NOT NULL CHECK (metric IN ('FINAL_TORQUE', 'FINAL_ANGLE', 'TOTAL_TIME')),
    baseline_id bigint,
    value       decimal(18, 6),
    mr_value    decimal(18, 6) CHECK (mr_value >= 0),
    i_signal    varchar(20) NOT NULL CHECK (i_signal IN ('NORMAL', 'ABNORMAL', 'NOT_EVALUATED')),
    mr_signal   varchar(20) NOT NULL CHECK (mr_signal IN ('NORMAL', 'ABNORMAL', 'NOT_EVALUATED')),
    reason      text,
    PRIMARY KEY (run_id, metric),
    FOREIGN KEY (run_id) REFERENCES tightening_run (event_id),
    FOREIGN KEY (baseline_id) REFERENCES spc_baseline (id)
);

CREATE TABLE alert
(
    id          bigint AUTO_INCREMENT PRIMARY KEY,
    incident_id bigint       NOT NULL,
    run_id      char(36)     NOT NULL,
    type        varchar(20)  NOT NULL CHECK (type IN ('NOK', 'SPC', 'NOT_EVALUATED')),
    metrics     json         NOT NULL DEFAULT (json_array()) CHECK (json_type(metrics) = 'ARRAY'),
    occurred_at timestamp(6) NOT NULL,
    UNIQUE (run_id, type),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (run_id) REFERENCES tightening_run (event_id)
);

CREATE TABLE incident_product
(
    incident_id bigint       NOT NULL,
    product_id  varchar(80)  NOT NULL,
    reason      text         NOT NULL,
    linked_by   bigint,
    linked_at   timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (incident_id, product_id),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (product_id) REFERENCES product (id),
    FOREIGN KEY (linked_by) REFERENCES member (id)
);

CREATE TABLE ai_analysis
(
    id               bigint AUTO_INCREMENT PRIMARY KEY,
    machine_id       varchar(20)  NOT NULL,
    incident_id      bigint,
    requester_id     bigint       NOT NULL,
    position         char(1)      NOT NULL CHECK (position IN ('L', 'R')),
    sample_limit     int          NOT NULL CHECK (sample_limit > 0),
    question         text         NOT NULL,
    context_snapshot json         NOT NULL,
    status           varchar(20)  NOT NULL CHECK (status IN ('PENDING', 'SUCCESS', 'FAILED')),
    response         json,
    error_code       varchar(100),
    created_at       timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    completed_at     timestamp(6) NULL,
    FOREIGN KEY (machine_id) REFERENCES machine (id),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (requester_id) REFERENCES member (id)
);

CREATE TABLE response_record
(
    id              bigint AUTO_INCREMENT PRIMARY KEY,
    incident_id     bigint       NOT NULL,
    author_id       bigint       NOT NULL,
    analysis_id     bigint,
    title           varchar(200) NOT NULL,
    inspection_note text         NOT NULL,
    cause           text,
    action_note     text         NOT NULL,
    status          varchar(20)  NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED')),
    created_at      timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at      timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    deleted_at      timestamp(6) NULL,
    version         int          NOT NULL DEFAULT 0,
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (author_id) REFERENCES member (id),
    FOREIGN KEY (analysis_id) REFERENCES ai_analysis (id)
);

CREATE TABLE report_submission
(
    id                bigint AUTO_INCREMENT PRIMARY KEY,
    response_id       bigint       NOT NULL,
    submitted_by      bigint       NOT NULL,
    submitted_version int          NOT NULL,
    snapshot          json         NOT NULL,
    submitted_at      timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    reviewed_by       bigint,
    decision          varchar(20) CHECK (decision IN ('APPROVE', 'REJECT')),
    comment           text,
    reviewed_at       timestamp(6) NULL,
    UNIQUE (response_id, submitted_version),
    FOREIGN KEY (response_id) REFERENCES response_record (id),
    FOREIGN KEY (submitted_by) REFERENCES member (id),
    FOREIGN KEY (reviewed_by) REFERENCES member (id)
);

CREATE TABLE inspection
(
    id           bigint AUTO_INCREMENT PRIMARY KEY,
    product_id   varchar(80)  NOT NULL,
    inspector_id bigint       NOT NULL,
    result       varchar(20)  NOT NULL CHECK (result IN ('PASS', 'FAIL', 'INCONCLUSIVE')),
    note         text         NOT NULL,
    inspected_at timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (product_id) REFERENCES product (id),
    FOREIGN KEY (inspector_id) REFERENCES member (id)
);

CREATE TABLE quality_event
(
    id            bigint AUTO_INCREMENT PRIMARY KEY,
    product_id    varchar(80)  NOT NULL,
    actor_id      bigint,
    incident_id   bigint,
    inspection_id bigint,
    event_type    varchar(20)  NOT NULL
        CHECK (event_type IN ('AUTO_HOLD', 'MANUAL_HOLD', 'READY', 'INSPECT', 'APPROVE', 'SCRAP')),
    from_status   varchar(20),
    to_status     varchar(20)  NOT NULL,
    reason        text         NOT NULL,
    occurred_at   timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (product_id) REFERENCES product (id),
    FOREIGN KEY (actor_id) REFERENCES member (id),
    FOREIGN KEY (incident_id) REFERENCES incident (id),
    FOREIGN KEY (inspection_id) REFERENCES inspection (id)
);

CREATE INDEX idx_run_machine_time ON tightening_run (machine_id, ended_at DESC);
CREATE INDEX idx_run_machine_pos_seq ON tightening_run (machine_id, position, mode, sequence);
CREATE INDEX idx_run_test ON tightening_run (test_session_id);
CREATE INDEX idx_product_status_time ON product (mode, status, created_at DESC);
CREATE INDEX idx_alert_incident ON alert (incident_id, occurred_at DESC);
CREATE INDEX idx_response_incident ON response_record (incident_id, deleted_at);
CREATE INDEX idx_inspection_product ON inspection (product_id, inspected_at DESC, id DESC);
CREATE INDEX idx_quality_event_product ON quality_event (product_id, occurred_at DESC);
CREATE INDEX idx_ai_incident ON ai_analysis (incident_id, created_at DESC);
CREATE INDEX idx_command_machine ON machine_command (machine_id, requested_at DESC);

INSERT INTO machine (id, name)
VALUES ('M01', '1호기'),
       ('M02', '2호기'),
       ('M03', '3호기'),
       ('M04', '4호기'),
       ('M05', '5호기'),
       ('M06', '6호기'),
       ('M07', '7호기'),
       ('M08', '8호기');