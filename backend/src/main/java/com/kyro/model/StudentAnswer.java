package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "student_answers",
        uniqueConstraints = @UniqueConstraint(name = "uq_answer_attempt_question", columnNames = {"attempt_id", "question_id"}),
        indexes = {
                @Index(name = "ix_student_answers_attempt_id", columnList = "attempt_id"),
                @Index(name = "ix_student_answers_question_id", columnList = "question_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
public class StudentAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attempt_id", nullable = false)
    private ExaminationAttempt attempt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_option_id")
    private AnswerOption selectedOption;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now(ZoneOffset.UTC);

    public StudentAnswer(ExaminationAttempt attempt, Question question) {
        this.attempt = attempt;
        this.question = question;
        this.updatedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
