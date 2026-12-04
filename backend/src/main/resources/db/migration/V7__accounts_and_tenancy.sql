-- Phase 2: real tenancy, invite codes, email verification, password reset, lockout, 2FA, profile.

ALTER TABLE institutions
    ADD COLUMN updated_at TIMESTAMPTZ,
    ADD COLUMN contact_email VARCHAR(254),
    ADD COLUMN timezone VARCHAR(64) NOT NULL DEFAULT 'UTC',
    ADD COLUMN data_retention_days INT NOT NULL DEFAULT 365,
    ADD COLUMN proctoring_defaults JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD CONSTRAINT ck_institutions_retention CHECK (data_retention_days BETWEEN 30 AND 3650);

ALTER TABLE users
    ADD COLUMN approval_status VARCHAR(20) NOT NULL DEFAULT 'approved',
    ADD COLUMN email_verified_at TIMESTAMPTZ,
    ADD COLUMN avatar_path VARCHAR(300),
    ADD COLUMN password_changed_at TIMESTAMPTZ,
    ADD COLUMN totp_secret VARCHAR(300),
    ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_users_approval_status CHECK (approval_status IN ('pending', 'approved', 'rejected'));

-- Accounts that existed before verification was introduced are treated as verified (backward compatible).
UPDATE users SET email_verified_at = created_at WHERE email_verified_at IS NULL;

CREATE INDEX ix_users_approval_status ON users (institution_id, approval_status);

CREATE TABLE invite_codes (
    id BIGSERIAL PRIMARY KEY,
    institution_id BIGINT NOT NULL REFERENCES institutions (id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL,
    code VARCHAR(32) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    max_uses INT,
    use_count INT NOT NULL DEFAULT 0,
    expires_at TIMESTAMPTZ,
    created_by BIGINT REFERENCES users (id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_invite_codes_code UNIQUE (code),
    CONSTRAINT ck_invite_codes_role CHECK (role IN ('student', 'teacher')),
    CONSTRAINT ck_invite_codes_max_uses CHECK (max_uses IS NULL OR max_uses > 0)
);
CREATE INDEX ix_invite_codes_institution_role ON invite_codes (institution_id, role);

-- Tokens are stored as SHA-256 hashes only; single use (used_at) and expiring.
CREATE TABLE email_verification_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_email_verification_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_email_verification_tokens_user ON email_verification_tokens (user_id);

CREATE TABLE password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash VARCHAR(64) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    used_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_password_reset_token_hash UNIQUE (token_hash)
);
CREATE INDEX ix_password_reset_tokens_user ON password_reset_tokens (user_id);

-- Account lockout keyed by a hash of the normalized email, so unknown emails behave exactly like known ones
-- (no user enumeration through lockout behaviour).
CREATE TABLE login_throttle (
    key_hash VARCHAR(64) PRIMARY KEY,
    failures INT NOT NULL DEFAULT 0,
    locked_until TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL
);

ALTER TABLE invite_codes ENABLE ROW LEVEL SECURITY;
ALTER TABLE email_verification_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE password_reset_tokens ENABLE ROW LEVEL SECURITY;
ALTER TABLE login_throttle ENABLE ROW LEVEL SECURITY;
