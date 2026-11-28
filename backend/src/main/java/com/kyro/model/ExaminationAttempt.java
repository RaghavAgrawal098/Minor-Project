package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Entity
@Table(name = "examination_attempts",
        uniqueConstraints = @UniqueConstraint(name = "uq_attempt_exam_student", columnNames = {"examination_id", "student_id"}),
        indexes = {
                @Index(name = "ix_examination_attempts_examination_id", columnList = "examination_id"),
                @Index(name = "ix_examination_attempts_status", columnList = "status"),
                @Index(name = "ix_examination_attempts_student_id", columnList = "student_id")
        }
)
@Check(constraints = "status IN ('in_progress', 'submitted', 'expired')")
@Getter
@Setter
@NoArgsConstructor
public class ExaminationAttempt {

    public static final String ATTEMPT_IN_PROGRESS = "in_progress";
    public static final String ATTEMPT_SUBMITTED = "submitted";
    public static final String ATTEMPT_EXPIRED = "expired";
    public static final Set<String> FINAL_STATUSES = Set.of(ATTEMPT_SUBMITTED, ATTEMPT_EXPIRED);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "examination_id", nullable = false)
    private Examination examination;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(nullable = false, length = 20)
    private String status = ATTEMPT_IN_PROGRESS;

    @Column(name = "started_at", nullable = false)
    private OffsetDateTime startedAt = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "deadline_at", nullable = false)
    private OffsetDateTime deadlineAt;

    @Column(name = "submitted_at")
    private OffsetDateTime submittedAt;

    @Column(name = "max_marks", precision = 8, scale = 2)
    private BigDecimal maxMarks;

    @Column(precision = 8, scale = 2)
    private BigDecimal score;

    @Column(precision = 5, scale = 2)
    private BigDecimal percentage;

    private Boolean passed;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @OneToMany(mappedBy = "attempt", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<StudentAnswer> answers = new ArrayList<>();

    public ExaminationAttempt(Examination examination, User student, OffsetDateTime startedAt, OffsetDateTime deadlineAt) {
        this.examination = examination;
        this.student = student;
        this.status = ATTEMPT_IN_PROGRESS;
        this.startedAt = startedAt != null ? startedAt : OffsetDateTime.now(ZoneOffset.UTC);
        this.deadlineAt = deadlineAt;
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public boolean isFinal() {
        return FINAL_STATUSES.contains(this.status);
    }
}
