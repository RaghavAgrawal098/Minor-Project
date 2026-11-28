ALTER TABLE users
    ADD CONSTRAINT ck_users_role_allowed CHECK (role IN ('student', 'teacher', 'admin'));

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT REFERENCES users (id) ON DELETE SET NULL,
    institution_id BIGINT REFERENCES institutions (id) ON DELETE SET NULL,
    action VARCHAR(80) NOT NULL,
    subject_type VARCHAR(80),
    subject_id BIGINT,
    ip_address VARCHAR(45),
    user_agent VARCHAR(512),
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX ix_audit_logs_actor_user_id ON audit_logs (actor_user_id);
CREATE INDEX ix_audit_logs_institution_id ON audit_logs (institution_id);
CREATE INDEX ix_audit_logs_action ON audit_logs (action);
CREATE INDEX ix_audit_logs_created_at ON audit_logs (created_at);
