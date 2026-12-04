package com.kyro.admin;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

@Entity
@Table(name = "institutions")
@Getter
@Setter
@NoArgsConstructor
public class Institution {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt = OffsetDateTime.now(ZoneOffset.UTC);

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @Column(name = "contact_email", length = 254)
    private String contactEmail;

    @Column(nullable = false, length = 64)
    private String timezone = "UTC";

    @Column(name = "data_retention_days", nullable = false)
    private int dataRetentionDays = 365;

    /** Default proctoring policy for new exams (mode, maxViolations, requireFaceVerification...). */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "proctoring_defaults", nullable = false)
    private Map<String, Object> proctoringDefaults = new HashMap<>();

    public Institution(String name) {
        this.name = name;
    }
}
