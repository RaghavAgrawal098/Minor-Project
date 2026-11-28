package com.kyro.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "audit_logs", indexes = {
        @Index(name = "ix_audit_logs_actor_user_id", columnList = "actor_user_id"),
        @Index(name = "ix_audit_logs_institution_id", columnList = "institution_id"),
        @Index(name = "ix_audit_logs_action", columnList = "action"),
        @Index(name = "ix_audit_logs_created_at", columnList = "created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "actor_user_id")
    private Long actorUserId;

    @Column(name = "institution_id")
    private Long institutionId;

    @Column(nullable = false, length = 80)
    private String action;

    @Column(name = "subject_type", length = 80)
    private String subjectType;

    @Column(name = "subject_id")
    private Long subjectId;

    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    @Column(name = "user_agent", length = 512)
    private String userAgent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details", nullable = false)
    private Map<String, Object> details = new HashMap<>();

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    public AuditLog(String action, Long actorUserId, Long institutionId, String subjectType, Long subjectId,
                    String ipAddress, String userAgent, Map<String, Object> details) {
        this.action = action;
        this.actorUserId = actorUserId;
        this.institutionId = institutionId;
        this.subjectType = subjectType;
        this.subjectId = subjectId;
        this.ipAddress = ipAddress;
        this.userAgent = userAgent;
        this.details = details != null ? details : new HashMap<>();
        this.createdAt = OffsetDateTime.now(ZoneOffset.UTC);
    }
}
