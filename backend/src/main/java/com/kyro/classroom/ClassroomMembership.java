package com.kyro.classroom;

import com.kyro.auth.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "classroom_memberships")
@Getter
@Setter
@NoArgsConstructor
public class ClassroomMembership {

    public static final String ADDED_BY_JOIN_CODE = "join_code";
    public static final String ADDED_BY_TEACHER = "teacher";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "classroom_id", nullable = false)
    private Classroom classroom;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false)
    private User student;

    @Column(name = "added_by", nullable = false, length = 20)
    private String addedBy = ADDED_BY_JOIN_CODE;

    @Column(name = "joined_at", nullable = false)
    private OffsetDateTime joinedAt = OffsetDateTime.now(ZoneOffset.UTC);

    public ClassroomMembership(Classroom classroom, User student, String addedBy) {
        this.classroom = classroom;
        this.student = student;
        this.addedBy = addedBy;
    }
}
