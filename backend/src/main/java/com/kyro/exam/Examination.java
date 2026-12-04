package com.kyro.exam;

import com.kyro.auth.User;
import com.kyro.classroom.Classroom;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "examinations")
@Getter
@Setter
@NoArgsConstructor
public class Examination {
    public static final String DRAFT = "draft";
    public static final String PUBLISHED = "published";
    public static final String CLOSED = "closed";
    public static final String RESULT_IMMEDIATE = "immediate";
    public static final String RESULT_AFTER_END = "after_end";
    public static final String RESULT_MANUAL = "manual";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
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
    private boolean negativeMarkingEnabled;

    @Column(name = "negative_mark_value", nullable = false, precision = 6, scale = 2)
    private BigDecimal negativeMarkValue = BigDecimal.ZERO;

    @Column(nullable = false, length = 20)
    private String status = DRAFT;

    @Column(name = "result_visibility", nullable = false, length = 20)
    private String resultVisibility = RESULT_IMMEDIATE;

    @Column(name = "results_released", nullable = false)
    private boolean resultsReleased;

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

    public boolean isDraft() { return DRAFT.equals(status); }
    public boolean isPublished() { return PUBLISHED.equals(status); }
    public boolean isClosed() { return CLOSED.equals(status); }

    public boolean isOpenForAttempts(OffsetDateTime now) {
        return isPublished() && !now.isBefore(startsAt) && !now.isAfter(endsAt);
    }

    public String availability(OffsetDateTime now) {
        if (now.isBefore(startsAt)) return "upcoming";
        if (now.isAfter(endsAt)) return "ended";
        return "active";
    }

    public boolean resultsVisibleToStudents(OffsetDateTime now) {
        return switch (resultVisibility) {
            case RESULT_IMMEDIATE -> true;
            case RESULT_AFTER_END -> now.isAfter(endsAt) || resultsReleased;
            default -> resultsReleased;
        };
    }
}
