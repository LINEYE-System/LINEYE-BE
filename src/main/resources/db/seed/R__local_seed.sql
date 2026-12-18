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