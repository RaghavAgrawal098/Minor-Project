package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.Check;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

@Entity
@Table(name = "users", indexes = {
        @Index(name = "ix_users_email", columnList = "email", unique = true),
        @Index(name = "ix_users_institution_id", columnList = "institution_id"),
        @Index(name = "ix_users_role", columnList = "role")
})
@Check(constraints = "role IN ('student', 'teacher', 'admin')")
@Getter
@Setter
@NoArgsConstructor
public class User {

    public static final String ROLE_STUDENT = "student";
    public static final String ROLE_TEACHER = "teacher";
    public static final String ROLE_ADMIN = "admin";
    public static final Set<String> ALLOWED_ROLES = Set.of(ROLE_STUDENT, ROLE_TEACHER, ROLE_ADMIN);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "institution_id", insertable = false, updatable = false)
    private Institution institution;

    @Column(nullable = false, length = 120)
    private String name;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash", nullable = false, length = 256)
    private String passwordHash;

    @Column(nullable = false, length = 20)
    private String role = ROLE_STUDENT;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "last_login_at")
    private OffsetDateTime lastLoginAt;

    public User(Long institutionId, String name, String email, String role) {
        this.institutionId = institutionId;
        this.name = name;
        setEmail(email);
        setRole(role);
        this.active = true;
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }

    public void setEmail(String email) {
        if (email != null) {
            this.email = email.trim().toLowerCase();
        } else {
            this.email = null;
        }
    }

    public void setRole(String role) {
        if (role == null || !ALLOWED_ROLES.contains(role)) {
            throw new IllegalArgumentException("Invalid role: " + role);
        }
        this.role = role;
    }

    public boolean isStaff() {
        return ROLE_TEACHER.equals(this.role) || ROLE_ADMIN.equals(this.role);
    }

    public String getDashboardEndpoint() {
        if (ROLE_STUDENT.equals(this.role)) {
            return "/student/dashboard";
        }
        if (ROLE_TEACHER.equals(this.role)) {
            return "/teacher/dashboard";
        }
        return "/dashboard/admin";
    }
}
