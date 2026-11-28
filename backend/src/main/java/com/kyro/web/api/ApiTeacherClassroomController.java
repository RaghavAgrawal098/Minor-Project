package com.kyro.web.api;

import com.kyro.model.*;
import com.kyro.repository.*;
import com.kyro.security.UserPrincipal;
import com.kyro.service.AuditService;
import com.kyro.service.ClassroomService;
import com.kyro.web.dto.ClassroomForm;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.InputStream;
import java.util.*;

@RestController
@RequestMapping("/api/teacher/classrooms")
@RequiredArgsConstructor
public class ApiTeacherClassroomController {

    private final ClassroomRepository classroomRepository;
    private final ClassroomMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final ClassroomService classroomService;
    private final AuditService auditService;

    public record AddStudentRequest(String email) {}

    @GetMapping
    public ResponseEntity<?> listClassrooms(@AuthenticationPrincipal UserPrincipal principal) {
        List<Classroom> list = User.ROLE_ADMIN.equals(principal.getRole())
                ? classroomRepository.findByInstitutionIdOrderByNameAsc(principal.getInstitutionId())
                : classroomRepository.findByTeacherIdOrderByNameAsc(principal.getId());
        return ResponseEntity.ok(list.stream().map(this::dtoClassroom).toList());
    }

    @PostMapping
    public ResponseEntity<?> createClassroom(@Valid @RequestBody ClassroomForm form, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = classroomService.createClassroom(principal.getUser(), form.getName().trim(), form.getSubject());
        return ResponseEntity.status(HttpStatus.CREATED).body(dtoClassroom(c));
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getClassroom(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        List<ClassroomMembership> members = membershipRepository.findByClassroomId(c.getId());
        Map<String, Object> out = new HashMap<>(dtoClassroom(c));
        out.put("members", members.stream().map(m -> Map.of(
                "studentId", m.getStudent().getId(), "name", m.getStudent().getName(),
                "email", m.getStudent().getEmail(), "addedBy", m.getAddedBy(), "joinedAt", m.getJoinedAt().toString()
        )).toList());
        return ResponseEntity.ok(out);
    }

    @PostMapping("/{id}/regenerate-code")
    public ResponseEntity<?> regenerateCode(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        String oldCode = c.getJoinCode();
        String newCode = classroomService.regenerateJoinCode(c);
        auditService.logAction(AuditService.CLASSROOM_CODE_REGENERATED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), Map.of("old_code", oldCode, "new_code", newCode));
        return ResponseEntity.ok(Map.of("newJoinCode", newCode));
    }

    @PostMapping("/{id}/archive")
    public ResponseEntity<?> archive(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        c.setActive(false);
        classroomRepository.save(c);
        auditService.logAction(AuditService.CLASSROOM_ARCHIVED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
        return ResponseEntity.ok(Map.of("active", false));
    }

    @PostMapping("/{id}/reactivate")
    public ResponseEntity<?> reactivate(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        c.setActive(true);
        classroomRepository.save(c);
        auditService.logAction(AuditService.CLASSROOM_REACTIVATED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
        return ResponseEntity.ok(Map.of("active", true));
    }

    @PostMapping("/{id}/students")
    public ResponseEntity<?> addStudent(@PathVariable Long id, @RequestBody AddStudentRequest req, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        User student = userRepository.findByEmailAndInstitutionId(req.email().trim().toLowerCase(), principal.getInstitutionId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No student account found with that email."));
        if (!User.ROLE_STUDENT.equals(student.getRole())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User is not a student.");
        if (membershipRepository.findByClassroomIdAndStudentId(c.getId(), student.getId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Student is already in this classroom.");
        }

        classroomService.addMember(c, student, ClassroomMembership.ADDED_BY_TEACHER);
        auditService.logAction(AuditService.CLASSROOM_STUDENT_ADDED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
        return ResponseEntity.ok(Map.of("added", true, "studentEmail", student.getEmail()));
    }

    @DeleteMapping("/{id}/students/{studentId}")
    public ResponseEntity<?> removeStudent(@PathVariable Long id, @PathVariable Long studentId, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        ClassroomMembership mem = membershipRepository.findByClassroomIdAndStudentId(c.getId(), studentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Membership not found"));
        membershipRepository.delete(mem);
        auditService.logAction(AuditService.CLASSROOM_STUDENT_REMOVED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
        return ResponseEntity.ok(Map.of("removed", true));
    }

    @PostMapping("/{id}/bulk-add")
    public ResponseEntity<?> bulkAdd(@PathVariable Long id, @RequestParam("file") MultipartFile file, @AuthenticationPrincipal UserPrincipal principal) {
        Classroom c = getOwnedClassroomOr404(id, principal);
        try (InputStream in = file.getInputStream()) {
            ClassroomService.BulkImportResult res = classroomService.importStudentsFromCsv(c, in, principal.getId());
            auditService.logAction(AuditService.CLASSROOM_STUDENTS_IMPORTED, principal.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
            return ResponseEntity.ok(Map.of("addedCount", res.addedCount(), "alreadyMembers", res.alreadyMembers(), "unmatchedEmails", res.unmatchedEmails()));
        } catch (Exception ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Failed to parse CSV: " + ex.getMessage());
        }
    }

    private Classroom getOwnedClassroomOr404(Long id, UserPrincipal principal) {
        return (User.ROLE_ADMIN.equals(principal.getRole())
                ? classroomRepository.findByIdAndInstitutionId(id, principal.getInstitutionId())
                : classroomRepository.findByIdAndTeacherId(id, principal.getId()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Classroom not found"));
    }

    private Map<String, Object> dtoClassroom(Classroom c) {
        return Map.of("id", c.getId(), "name", c.getName(), "subject", c.getSubject() != null ? c.getSubject() : "",
                "joinCode", c.getJoinCode(), "active", c.isActive(), "studentCount", c.getStudentCount());
    }
}
