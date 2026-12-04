package com.kyro.admin.dto;

import jakarta.validation.constraints.*;

import java.time.OffsetDateTime;
import java.util.Map;

public final class AdminDtos {
    private AdminDtos() {}

    public record AdminUserResponse(Long id, String name, String email, String role, boolean active, String approvalStatus,
                                    boolean emailVerified, boolean twoFactorEnabled, OffsetDateTime createdAt, OffsetDateTime lastLoginAt) {}

    public record RoleChangeRequest(@NotBlank @Pattern(regexp = "student|teacher|admin", message = "Invalid role.") String role) {}

    public record RejectRequest(@Size(max = 500) String reason) {}

    public record InstitutionResponse(Long id, String name, String contactEmail, String timezone, int dataRetentionDays,
                                      Map<String, Object> proctoringDefaults, OffsetDateTime createdAt) {}

    public record InstitutionUpdateRequest(
            @NotBlank @Size(max = 150) String name,
            @Email @Size(max = 254) String contactEmail,
            @Size(max = 64) String timezone,
            @Min(30) @Max(3650) Integer dataRetentionDays,
            Map<String, Object> proctoringDefaults) {}

    public record CreateInstitutionRequest(
            @NotBlank @Size(max = 150) String name,
            @NotBlank @Size(min = 2, max = 120) String adminName,
            @NotBlank @Email @Size(max = 254) String adminEmail) {}

    public record CreateInstitutionResponse(Long institutionId, Long adminUserId, String message) {}

    public record InviteCodeResponse(Long id, String role, String code, boolean active, Integer maxUses, int useCount,
                                     OffsetDateTime expiresAt, OffsetDateTime createdAt) {}

    public record RotateInviteRequest(@NotBlank @Pattern(regexp = "student|teacher", message = "Role must be student or teacher.") String role,
                                      @Min(1) @Max(100000) Integer maxUses,
                                      @Min(1) @Max(365) Integer expiresInDays) {}

    public record AuditLogResponse(Long id, OffsetDateTime createdAt, String action, Long actorUserId, String actorEmail,
                                   String subjectType, Long subjectId, String ipAddress, Map<String, Object> details) {}

    public record SystemHealthResponse(String status, String database, String flywayVersion, long activeSessions,
                                       long users, long pendingApprovals, long uptimeSeconds, long heapUsedMb, long heapMaxMb,
                                       boolean mailConfigured, boolean storageConfigured, String javaVersion) {}

    public record BiometricDeleteResponse(Long userId, int itemsDeleted) {}
}
