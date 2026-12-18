-- 로그인 리프레시 토큰 (SHA-256 해시만 저장)
CREATE TABLE refresh_token
(
    id         bigint AUTO_INCREMENT PRIMARY KEY,
    member_id  bigint       NOT NULL,
    token_hash char(64)     NOT NULL UNIQUE,
    expires_at timestamp(6) NOT NULL,
    created_at timestamp(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    FOREIGN KEY (member_id) REFERENCES member (id)
);