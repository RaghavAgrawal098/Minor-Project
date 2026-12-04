package com.kyro.auth;

import com.kyro.security.SessionUser;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Set;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {

    public static final String ROLE_STUDENT = "student";
    public static final String ROLE_TEACHER = "teacher";
    public static final String ROLE_ADMIN = "admin";
    public static final Set<String> ROLES = Set.of(ROLE_STUDENT, ROLE_TEACHER, ROLE_ADMIN);
    public static final String PENDING = "pending";
    public static final String APPROVED = "approved";
    public static final String REJECTED = "rejected";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "institution_id", nullable = false)
    private Long institutionId;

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

    @Column(name = "approval_status", nullable = false, length = 20)
    private String approvalStatus = APPROVED;

    @Column(name = "email_verified_at")
    private OffsetDateTime emailVerifiedAt;

    @Column(name = "avatar_path", length = 300)
    private String avatarPath;

    @Column(name = "password_changed_at")
    private OffsetDateTime passwordChangedAt;

    /** AES-GCM encrypted base32 TOTP secret (see {@link com.kyro.security.SecretBox}). */
    @Column(name = "totp_secret", length = 300)
    private String totpSecret;

    @Column(name = "totp_enabled", nullable = false)
    private boolean totpEnabled;

    @Column(name = "deleted_at")
    private OffsetDateTime deletedAt;

    public boolean isEmailVerified() { return emailVerifiedAt != null; }
    public boolean isApproved() { return APPROVED.equals(approvalStatus); }
    public boolean isDeleted() { return deletedAt != null; }

    /** May this account sign in (password already checked)? */
    public boolean canSignIn() { return active && !isDeleted() && isEmailVerified() && isApproved(); }

    public User(Long institutionId, String name, String email, String role) {
        this.institutionId = institutionId;
        this.name = name;
        setEmail(email);
        setRole(role);
    }

    public void setEmail(String email) {
        this.email = email == null ? null : email.trim().toLowerCase();
    }

    public void setRole(String role) {
        if (role == null || !ROLES.contains(role)) throw new IllegalArgumentException("Invalid role: " + role);
        this.role = role;
    }

    public SessionUser toSessionUser() {
        return new SessionUser(id, institutionId, role, email, name);
    }
}
