package com.kyro.security;

import java.io.Serial;
import java.io.Serializable;
import java.security.Principal;

/**
 * The authenticated principal stored in the (JDBC-persisted) session. Deliberately a small immutable
 * snapshot instead of the JPA entity: it must be Java-serializable and must not drag lazy relations along.
 * Any change that affects these fields (role, approval, deactivation) revokes the user's sessions.
 * {@link #getName()} is the user id, which is what Spring Session indexes as PRINCIPAL_NAME.
 */
public record SessionUser(Long id, Long institutionId, String role, String email, String name)
        implements Principal, Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public static final String STUDENT = "student";
    public static final String TEACHER = "teacher";
    public static final String ADMIN = "admin";

    @Override
    public String getName() {
        return String.valueOf(id);
    }

    public boolean isAdmin() { return ADMIN.equals(role); }
    public boolean isTeacher() { return TEACHER.equals(role); }
    public boolean isStudent() { return STUDENT.equals(role); }
    public boolean isStaff() { return isTeacher() || isAdmin(); }
}
