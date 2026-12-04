package com.kyro.admin;

import com.kyro.admin.dto.AdminDtos.*;
import com.kyro.common.PageResponse;
import com.kyro.common.Paging;
import com.kyro.security.SessionUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Set;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private static final Set<String> USER_SORT = Set.of("name", "email", "createdAt", "lastLoginAt", "role");

    private final AdminService admin;

    @GetMapping("/approvals")
    public PageResponse<AdminUserResponse> approvals(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) Integer page,
                                                     @RequestParam(required = false) Integer size) {
        return admin.approvals(me, Paging.of(page, size, null, USER_SORT, Sort.by("createdAt")));
    }

    @GetMapping("/users")
    public PageResponse<AdminUserResponse> users(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) String role,
                                                 @RequestParam(required = false) String status, @RequestParam(required = false) String q,
                                                 @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size,
                                                 @RequestParam(required = false) String sort) {
        return admin.listUsers(me, role, status, q, Paging.of(page, size, sort, USER_SORT, Sort.by("name")));
    }

    @PostMapping("/users/{id}/approve")
    public AdminUserResponse approve(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.approve(me, id);
    }

    @PostMapping("/users/{id}/reject")
    public AdminUserResponse reject(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody(required = false) RejectRequest req) {
        return admin.reject(me, id, req != null ? req.reason() : null);
    }

    @PostMapping("/users/{id}/activate")
    public AdminUserResponse activate(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.setActive(me, id, true);
    }

    @PostMapping("/users/{id}/deactivate")
    public AdminUserResponse deactivate(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.setActive(me, id, false);
    }

    @PutMapping("/users/{id}/role")
    public AdminUserResponse role(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody RoleChangeRequest req) {
        return admin.changeRole(me, id, req.role());
    }

    @PostMapping("/users/{id}/force-password-reset")
    public AdminUserResponse forceReset(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.forcePasswordReset(me, id);
    }

    @PostMapping("/users/{id}/biometric-data/delete")
    public BiometricDeleteResponse deleteBiometrics(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.deleteBiometrics(me, id);
    }

    @GetMapping("/institution")
    public InstitutionResponse institution(@AuthenticationPrincipal SessionUser me) {
        return admin.institution(me);
    }

    @PutMapping("/institution")
    public InstitutionResponse updateInstitution(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody InstitutionUpdateRequest req) {
        return admin.updateInstitution(me, req);
    }

    @PostMapping("/institutions")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateInstitutionResponse createInstitution(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody CreateInstitutionRequest req) {
        return admin.createInstitution(me, req);
    }

    @GetMapping("/invite-codes")
    public List<InviteCodeResponse> inviteCodes(@AuthenticationPrincipal SessionUser me) {
        return admin.inviteCodes(me);
    }

    @PostMapping("/invite-codes/rotate")
    @ResponseStatus(HttpStatus.CREATED)
    public InviteCodeResponse rotate(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody RotateInviteRequest req) {
        return admin.rotateInvite(me, req);
    }

    @PostMapping("/invite-codes/{id}/disable")
    public InviteCodeResponse disable(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return admin.disableInvite(me, id);
    }

    @GetMapping("/audit-logs")
    public PageResponse<AuditLogResponse> auditLogs(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) String action,
                                                    @RequestParam(required = false) Long actorId, @RequestParam(required = false) String subjectType,
                                                    @RequestParam(required = false) Long subjectId,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
                                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
                                                    @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return admin.auditLogs(me, action, actorId, subjectType, subjectId, from, to,
                Paging.of(page, size, null, Set.of(), Sort.by(Sort.Direction.DESC, "createdAt")));
    }

    @GetMapping("/audit-logs/export")
    public ResponseEntity<String> exportAudit(@AuthenticationPrincipal SessionUser me, @RequestParam(required = false) String action,
                                              @RequestParam(required = false) Long actorId, @RequestParam(required = false) String subjectType,
                                              @RequestParam(required = false) Long subjectId,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to) {
        return ResponseEntity.ok().contentType(new MediaType("text", "csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-log.csv\"")
                .body(admin.exportAuditCsv(me, action, actorId, subjectType, subjectId, from, to));
    }

    @GetMapping("/health")
    public SystemHealthResponse health(@AuthenticationPrincipal SessionUser me) {
        return admin.health(me);
    }
}
