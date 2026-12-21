-- 대응 건당 진행 중(삭제되지 않은) 조치 기록은 1개만 허용
-- 삭제된 기록은 NULL이 되어 UNIQUE 검사에서 빠진다 (uq_incident_open과 같은 방식)
CREATE UNIQUE INDEX uq_response_active ON response_record ((CASE WHEN deleted_at IS NULL THEN incident_id END) );