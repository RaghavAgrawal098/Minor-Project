package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "classrooms", indexes = {
        @Index(name = "ix_classrooms_institution_id", columnList = "institution_id"),
        @Index(name = "ix_classrooms_teacher_id", columnList = "teacher_id"),
        @Index(name = "ix_classrooms_join_code", columnList = "join_code")
})
@Getter
@Setter
@NoArgsConstructor
public class Classroom {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "teacher_id", nullable = false)
    private User teacher;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(length = 120)
    private String subject;

    @Column(name = "join_code", nullable = false, unique = true, length = 12)
    private String joinCode;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @OneToMany(mappedBy = "classroom", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ClassroomMembership> memberships = new ArrayList<>();

    @OneToMany(mappedBy = "classroom")
    private List<Examination> examinations = new ArrayList<>();

    public Classroom(Long institutionId, User teacher, String name, String subject, String joinCode) {
        this.institutionId = institutionId;
        this.teacher = teacher;
        this.name = name;
        this.subject = subject;
        this.joinCode = joinCode;
        this.active = true;
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public int getStudentCount() {
        return memberships != null ? memberships.size() : 0;
    }
}
