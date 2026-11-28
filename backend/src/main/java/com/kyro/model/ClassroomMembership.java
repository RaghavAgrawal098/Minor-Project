package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "classroom_memberships",
        uniqueConstraints = @UniqueConstraint(name = "uq_classroom_membership", columnNames = {"classroom_id", "student_id"}),
        indexes = {
                @Index(name = "ix_classroom_memberships_classroom_id", columnList = "classroom_id"),
                @Index(name = "ix_classroom_memberships_student_id", columnList = "student_id")
        }
)
@Check(constraints = "added_by IN ('join_code', 'teacher')")
@Getter
@Setter
@NoArgsConstructor
public class ClassroomMembership {

    public static final String ADDED_BY_JOIN_CODE = "join_code";
    public static final String ADDED_BY_TEACHER = "teacher";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(name = "added_by", nullable = false, length = 20)
    private String addedBy = ADDED_BY_JOIN_CODE;

    @Column(name = "joined_at", nullable = false)
    private OffsetDateTime joinedAt = OffsetDateTime.now(ZoneOffset.UTC);

    public ClassroomMembership(Classroom classroom, User student, String addedBy) {
        this.classroom = classroom;
        this.student = student;
        this.addedBy = addedBy != null ? addedBy : ADDED_BY_JOIN_CODE;
        this.joinedAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
