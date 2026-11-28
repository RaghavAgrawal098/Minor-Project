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

@Entity
@Table(name = "examinations", indexes = {
        @Index(name = "ix_examinations_institution_id", columnList = "institution_id"),
        @Index(name = "ix_examinations_status", columnList = "status"),
        @Index(name = "ix_examinations_teacher_id", columnList = "teacher_id"),
        @Index(name = "ix_examinations_classroom_id", columnList = "classroom_id")
})
@Check(constraints = "status IN ('draft', 'published', 'closed') " +
        "AND result_visibility IN ('immediate', 'after_end', 'manual') " +
        "AND duration_minutes > 0 AND ends_at > starts_at " +
        "AND passing_marks >= 0 AND max_marks >= 0 AND negative_mark_value >= 0")
@Getter
@Setter
@NoArgsConstructor
public class Examination {
    public static final String EXAM_DRAFT = "draft";
    public static final String EXAM_PUBLISHED = "published";
    public static final String EXAM_CLOSED = "closed";
    public static final String RESULT_IMMEDIATE = "immediate";
    public static final String RESULT_AFTER_END = "after_end";
    public static final String RESULT_MANUAL = "manual";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id")
    private Classroom classroom;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(length = 120)
    private String subject;

    @Column(name = "starts_at", nullable = false)
    private OffsetDateTime startsAt;

    @Column(name = "ends_at", nullable = false)
    private OffsetDateTime endsAt;

    @Column(name = "duration_minutes", nullable = false)
    private Integer durationMinutes;

    @Column(name = "max_marks", nullable = false, precision = 8, scale = 2)
    private BigDecimal maxMarks = BigDecimal.ZERO;

    @Column(name = "passing_marks", nullable = false, precision = 8, scale = 2)
    private BigDecimal passingMarks = BigDecimal.ZERO;

    @Column(name = "negative_marking_enabled", nullable = false)
    private boolean negativeMarkingEnabled = false;

    @Column(name = "negative_mark_value", nullable = false, precision = 6, scale = 2)
    private BigDecimal negativeMarkValue = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    private String status = EXAM_DRAFT;

    @Column(name = "result_visibility", nullable = false, length = 20)
    private String resultVisibility = RESULT_IMMEDIATE;

    @Column(name = "results_released", nullable = false)
    private boolean resultsReleased = false;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "published_at")
    private OffsetDateTime publishedAt;

    @Column(name = "closed_at")
    private OffsetDateTime closedAt;

    @OneToMany(mappedBy = "examination", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("orderIndex ASC")
    private List<Question> questions = new ArrayList<>();

    @OneToMany(mappedBy = "examination", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ExaminationAttempt> attempts = new ArrayList<>();

    public boolean isDraft() { return EXAM_DRAFT.equals(this.status); }
    public boolean isPublished() { return EXAM_PUBLISHED.equals(this.status); }
    public boolean isClosed() { return EXAM_CLOSED.equals(this.status); }

    public String availabilityState() {
        return availabilityState(OffsetDateTime.now(ZoneOffset.UTC));
    }

    public String availabilityState(OffsetDateTime now) {
        OffsetDateTime t = now != null ? now : OffsetDateTime.now(ZoneOffset.UTC);
        if (t.isBefore(this.startsAt)) return "upcoming";
        if (t.isAfter(this.endsAt)) return "ended";
        return "active";
    }

    public boolean isOpenForAttempts() {
        return isOpenForAttempts(OffsetDateTime.now(ZoneOffset.UTC));
    }

    public boolean isOpenForAttempts(OffsetDateTime now) {
        OffsetDateTime t = now != null ? now : OffsetDateTime.now(ZoneOffset.UTC);
        return isPublished() && !t.isBefore(this.startsAt) && !t.isAfter(this.endsAt);
    }

    public boolean resultsVisibleToStudents() {
        return resultsVisibleToStudents(OffsetDateTime.now(ZoneOffset.UTC));
    }

    public boolean resultsVisibleToStudents(OffsetDateTime now) {
        if (RESULT_IMMEDIATE.equals(this.resultVisibility)) return true;
        if (RESULT_AFTER_END.equals(this.resultVisibility)) {
            OffsetDateTime t = now != null ? now : OffsetDateTime.now(ZoneOffset.UTC);
            return t.isAfter(this.endsAt);
        }
        return RESULT_MANUAL.equals(this.resultVisibility) && this.resultsReleased;
    }
}
