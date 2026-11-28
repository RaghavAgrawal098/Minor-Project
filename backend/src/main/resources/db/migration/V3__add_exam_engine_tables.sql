CREATE TABLE examinations (
    id BIGSERIAL PRIMARY KEY,
    teacher_id BIGINT NOT NULL REFERENCES users (id),
    institution_id BIGINT NOT NULL REFERENCES institutions (id),
    title VARCHAR(200) NOT NULL,
    description TEXT,
    subject VARCHAR(120),
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    duration_minutes INT NOT NULL,
    max_marks NUMERIC(8, 2) NOT NULL DEFAULT 0,
    passing_marks NUMERIC(8, 2) NOT NULL DEFAULT 0,
    negative_marking_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    negative_mark_value NUMERIC(6, 2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'draft',
    result_visibility VARCHAR(20) NOT NULL DEFAULT 'immediate',
    results_released BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    closed_at TIMESTAMPTZ,
    CONSTRAINT ck_examinations_status_valid CHECK (status IN ('draft', 'published', 'closed')),
    CONSTRAINT ck_examinations_result_visibility_valid CHECK (result_visibility IN ('immediate', 'after_end', 'manual')),
    CONSTRAINT ck_examinations_duration_positive CHECK (duration_minutes > 0),
    CONSTRAINT ck_examinations_window_valid CHECK (ends_at > starts_at),
    CONSTRAINT ck_examinations_passing_marks_nonneg CHECK (passing_marks >= 0),
    CONSTRAINT ck_examinations_max_marks_nonneg CHECK (max_marks >= 0),
    CONSTRAINT ck_examinations_negative_mark_nonneg CHECK (negative_mark_value >= 0)
);

CREATE INDEX ix_examinations_institution_id ON examinations (institution_id);
CREATE INDEX ix_examinations_status ON examinations (status);
CREATE INDEX ix_examinations_teacher_id ON examinations (teacher_id);

CREATE TABLE questions (
    id BIGSERIAL PRIMARY KEY,
    examination_id BIGINT NOT NULL REFERENCES examinations (id) ON DELETE CASCADE,
    text TEXT NOT NULL,
    marks NUMERIC(6, 2) NOT NULL DEFAULT 1,
    order_index INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_questions_marks_positive CHECK (marks > 0),
    CONSTRAINT uq_question_exam_order UNIQUE (examination_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX ix_questions_examination_id ON questions (examination_id);

CREATE TABLE answer_options (
    id BIGSERIAL PRIMARY KEY,
    question_id BIGINT NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    text VARCHAR(500) NOT NULL,
    is_correct BOOLEAN NOT NULL DEFAULT FALSE,
    order_index INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_option_question_order UNIQUE (question_id, order_index) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX ix_answer_options_question_id ON answer_options (question_id);

CREATE TABLE examination_attempts (
    id BIGSERIAL PRIMARY KEY,
    examination_id BIGINT NOT NULL REFERENCES examinations (id) ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES users (id),
    status VARCHAR(20) NOT NULL DEFAULT 'in_progress',
    started_at TIMESTAMPTZ NOT NULL,
    deadline_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    max_marks NUMERIC(8, 2),
    score NUMERIC(8, 2),
    percentage NUMERIC(5, 2),
    passed BOOLEAN,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_attempts_status_valid CHECK (status IN ('in_progress', 'submitted', 'expired')),
    CONSTRAINT uq_attempt_exam_student UNIQUE (examination_id, student_id)
);

CREATE INDEX ix_examination_attempts_examination_id ON examination_attempts (examination_id);
CREATE INDEX ix_examination_attempts_status ON examination_attempts (status);
CREATE INDEX ix_examination_attempts_student_id ON examination_attempts (student_id);

CREATE TABLE student_answers (
    id BIGSERIAL PRIMARY KEY,
    attempt_id BIGINT NOT NULL REFERENCES examination_attempts (id) ON DELETE CASCADE,
    question_id BIGINT NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    selected_option_id BIGINT REFERENCES answer_options (id) ON DELETE CASCADE,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_answer_attempt_question UNIQUE (attempt_id, question_id)
);

CREATE INDEX ix_student_answers_attempt_id ON student_answers (attempt_id);
CREATE INDEX ix_student_answers_question_id ON student_answers (question_id);
