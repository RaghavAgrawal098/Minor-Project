CREATE TABLE classrooms (
    id BIGSERIAL PRIMARY KEY,
    institution_id BIGINT NOT NULL REFERENCES institutions (id),
    teacher_id BIGINT NOT NULL REFERENCES users (id),
    name VARCHAR(120) NOT NULL,
    subject VARCHAR(120),
    join_code VARCHAR(12) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_classrooms_join_code UNIQUE (join_code)
);

CREATE INDEX ix_classrooms_institution_id ON classrooms (institution_id);
CREATE INDEX ix_classrooms_teacher_id ON classrooms (teacher_id);
CREATE INDEX ix_classrooms_join_code ON classrooms (join_code);

CREATE TABLE classroom_memberships (
    id BIGSERIAL PRIMARY KEY,
    classroom_id BIGINT NOT NULL REFERENCES classrooms (id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    added_by VARCHAR(20) NOT NULL DEFAULT 'join_code',
    joined_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_classroom_membership UNIQUE (classroom_id, student_id),
    CONSTRAINT ck_classroom_membership_added_by_valid CHECK (added_by IN ('join_code', 'teacher'))
);

CREATE INDEX ix_classroom_memberships_classroom_id ON classroom_memberships (classroom_id);
CREATE INDEX ix_classroom_memberships_student_id ON classroom_memberships (student_id);

ALTER TABLE examinations ADD COLUMN classroom_id BIGINT REFERENCES classrooms (id);
CREATE INDEX ix_examinations_classroom_id ON examinations (classroom_id);
