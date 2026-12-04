package com.kyro.classroom;

import com.kyro.audit.AuditService;
import com.kyro.auth.User;
import com.kyro.auth.UserRepository;
import com.kyro.classroom.dto.ClassroomDtos.*;
import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.common.Texts;
import com.kyro.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ClassroomService {

    static final int CODE_LENGTH = 7;
    static final int MAX_CSV_ROWS = 2000;

    private final ClassroomRepository classrooms;
    private final ClassroomMembershipRepository memberships;
    private final UserRepository users;
    private final AuditService audit;

    // ---------------------------------------------------------------- access

    /** Teachers see their own classrooms; admins see every classroom of their institution. Others: 404. */
    @Transactional(readOnly = true)
    public Classroom requireManaged(Long id, SessionUser me) {
        Optional<Classroom> c = me.isAdmin() ? classrooms.findByIdAndInstitutionId(id, me.institutionId())
                : me.isTeacher() ? classrooms.findByIdAndTeacherId(id, me.id()) : Optional.empty();
        return c.orElseThrow(() -> ApiException.notFound("Classroom"));
    }

    public String generateJoinCode() {
        for (int i = 0; i < 20; i++) {
            String code = Texts.randomCode(CODE_LENGTH);
            if (!classrooms.existsByJoinCode(code)) return code;
        }
        throw new IllegalStateException("Could not generate a unique classroom join code.");
    }

    // ---------------------------------------------------------------- teacher

    @Transactional(readOnly = true)
    public PageResponse<ClassroomResponse> list(SessionUser me, Pageable pageable) {
        Page<Classroom> page = me.isAdmin() ? classrooms.findByInstitutionId(me.institutionId(), pageable)
                : classrooms.findByTeacherId(me.id(), pageable);
        Map<Long, Long> counts = counts(page.getContent());
        return PageResponse.of(page, c -> toResponse(c, counts.getOrDefault(c.getId(), 0L)));
    }

    @Transactional
    public ClassroomResponse create(SessionUser me, ClassroomRequest req) {
        User teacher = users.getReferenceById(me.id());
        Classroom c = classrooms.save(new Classroom(me.institutionId(), teacher, req.name().trim(), Texts.trimToNull(req.subject()), generateJoinCode()));
        audit.log(AuditService.CLASSROOM_CREATED, me.id(), me.institutionId(), "classroom", c.getId());
        return toResponse(c, 0);
    }

    @Transactional
    public ClassroomResponse update(SessionUser me, Long id, ClassroomRequest req) {
        Classroom c = requireManaged(id, me);
        c.setName(req.name().trim());
        c.setSubject(Texts.trimToNull(req.subject()));
        audit.log(AuditService.CLASSROOM_UPDATED, me.id(), me.institutionId(), "classroom", c.getId());
        return toResponse(c, memberships.countByClassroomId(c.getId()));
    }

    @Transactional(readOnly = true)
    public ClassroomDetailResponse detail(SessionUser me, Long id, Pageable pageable) {
        Classroom c = requireManaged(id, me);
        Page<ClassroomMembership> page = memberships.findByClassroomId(c.getId(), pageable);
        List<MemberResponse> members = page.getContent().stream()
                .map(m -> new MemberResponse(m.getStudent().getId(), m.getStudent().getName(), m.getStudent().getEmail(), m.getAddedBy(), m.getJoinedAt()))
                .toList();
        return new ClassroomDetailResponse(toResponse(c, page.getTotalElements()), members, page.getTotalElements());
    }

    @Transactional
    public JoinCodeResponse regenerateCode(SessionUser me, Long id) {
        Classroom c = requireManaged(id, me);
        String old = c.getJoinCode();
        c.setJoinCode(generateJoinCode());
        audit.log(AuditService.CLASSROOM_CODE_REGENERATED, me.id(), me.institutionId(), "classroom", c.getId(), Map.of("old_code", old, "new_code", c.getJoinCode()));
        return new JoinCodeResponse(c.getJoinCode());
    }

    @Transactional
    public ActiveResponse setActive(SessionUser me, Long id, boolean active) {
        Classroom c = requireManaged(id, me);
        c.setActive(active);
        audit.log(active ? AuditService.CLASSROOM_REACTIVATED : AuditService.CLASSROOM_ARCHIVED, me.id(), me.institutionId(), "classroom", c.getId());
        return new ActiveResponse(active);
    }

    @Transactional
    public MemberResponse addStudent(SessionUser me, Long id, String email) {
        Classroom c = requireManaged(id, me);
        User student = users.findByEmailIgnoreCaseAndInstitutionIdAndRole(Texts.normalizeEmail(email), c.getInstitutionId(), User.ROLE_STUDENT)
                .filter(User::isActive)
                .orElseThrow(() -> ApiException.notFound("Student account with that email"));
        if (memberships.existsByClassroomIdAndStudentId(c.getId(), student.getId())) {
            throw ApiException.conflict("Student is already in this classroom.");
        }
        ClassroomMembership m = memberships.save(new ClassroomMembership(c, student, ClassroomMembership.ADDED_BY_TEACHER));
        audit.log(AuditService.CLASSROOM_STUDENT_ADDED, me.id(), me.institutionId(), "classroom", c.getId(), Map.of("student_id", student.getId()));
        return new MemberResponse(student.getId(), student.getName(), student.getEmail(), m.getAddedBy(), m.getJoinedAt());
    }

    @Transactional
    public void removeStudent(SessionUser me, Long id, Long studentId) {
        Classroom c = requireManaged(id, me);
        ClassroomMembership m = memberships.findByClassroomIdAndStudentId(c.getId(), studentId)
                .orElseThrow(() -> ApiException.notFound("Membership"));
        memberships.delete(m);
        audit.log(AuditService.CLASSROOM_STUDENT_REMOVED, me.id(), me.institutionId(), "classroom", c.getId(), Map.of("student_id", studentId));
    }

    /**
     * CSV bulk add. The first column of each row is an email; a header row is skipped. Exactly one audit row
     * is written per import (old code wrote two). Students are matched within the classroom's institution.
     */
    @Transactional
    public BulkAddResponse bulkAdd(SessionUser me, Long id, InputStream csv) {
        Classroom c = requireManaged(id, me);
        LinkedHashSet<String> emails = new LinkedHashSet<>();
        List<String> invalid = new ArrayList<>();
        try (Reader reader = new InputStreamReader(csv, StandardCharsets.UTF_8)) {
            int rows = 0;
            for (CSVRecord rec : CSVFormat.DEFAULT.builder().setIgnoreEmptyLines(true).setTrim(true).build().parse(reader)) {
                if (++rows > MAX_CSV_ROWS) throw ApiException.badRequest("CSV has more than " + MAX_CSV_ROWS + " rows.");
                String first = rec.size() > 0 ? rec.get(0).replace("﻿", "").trim() : "";
                if (first.isEmpty()) continue;
                String lower = first.toLowerCase();
                if (rec.getRecordNumber() == 1 && (lower.equals("email") || lower.equals("e-mail") || lower.contains("email"))) continue;
                if (!lower.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$") || lower.length() > 254) {
                    invalid.add("Line " + rec.getRecordNumber() + ": not an email address");
                    continue;
                }
                emails.add(lower);
            }
        } catch (IOException | UncheckedIOException e) {
            throw ApiException.badRequest("Could not read that CSV file.");
        }
        if (emails.isEmpty()) return new BulkAddResponse(0, List.of(), List.of(), invalid);

        Map<String, User> found = users.findByEmailInAndInstitutionIdAndRole(emails, c.getInstitutionId(), User.ROLE_STUDENT).stream()
                .filter(User::isActive)
                .collect(Collectors.toMap(User::getEmail, Function.identity()));
        Set<Long> existing = found.isEmpty() ? Set.of()
                : memberships.findExistingMembers(c.getId(), found.values().stream().map(User::getId).toList());
        List<String> added = new ArrayList<>();
        List<String> already = new ArrayList<>();
        List<String> notFound = new ArrayList<>();
        for (String email : emails) {
            User u = found.get(email);
            if (u == null) notFound.add(email);
            else if (existing.contains(u.getId())) already.add(email);
            else {
                memberships.save(new ClassroomMembership(c, u, ClassroomMembership.ADDED_BY_TEACHER));
                added.add(email);
            }
        }
        audit.log(AuditService.CLASSROOM_STUDENTS_IMPORTED, me.id(), me.institutionId(), "classroom", c.getId(),
                Map.of("added", added.size(), "already_members", already.size(), "not_found", notFound.size()));
        return new BulkAddResponse(added.size(), already, notFound, invalid);
    }

    // ---------------------------------------------------------------- student

    @Transactional(readOnly = true)
    public List<StudentClassroomResponse> studentClassrooms(SessionUser me) {
        return memberships.findByStudentIdOrderByJoinedAtDesc(me.id()).stream()
                .filter(m -> m.getClassroom().isActive())
                .map(m -> new StudentClassroomResponse(m.getClassroom().getId(), m.getClassroom().getName(),
                        m.getClassroom().getSubject() != null ? m.getClassroom().getSubject() : "",
                        m.getClassroom().getTeacher().getName(), m.getJoinedAt()))
                .toList();
    }

    @Transactional
    public JoinResponse join(SessionUser me, String rawCode) {
        String code = rawCode == null ? "" : rawCode.trim().toUpperCase();
        Classroom c = classrooms.findByJoinCode(code)
                .filter(cl -> cl.getInstitutionId().equals(me.institutionId()))
                .orElseThrow(() -> ApiException.notFound("Classroom"));
        if (!c.isActive()) throw ApiException.badRequest("This classroom is archived.");
        if (!memberships.existsByClassroomIdAndStudentId(c.getId(), me.id())) {
            memberships.save(new ClassroomMembership(c, users.getReferenceById(me.id()), ClassroomMembership.ADDED_BY_JOIN_CODE));
            audit.log(AuditService.CLASSROOM_JOINED, me.id(), me.institutionId(), "classroom", c.getId());
        }
        return new JoinResponse(true, c.getId(), c.getName());
    }

    @Transactional(readOnly = true)
    public Set<Long> enrolledClassroomIds(Long studentId) {
        return memberships.findActiveClassroomIdsByStudentId(studentId);
    }

    // ---------------------------------------------------------------- mapping

    private Map<Long, Long> counts(Collection<Classroom> list) {
        if (list.isEmpty()) return Map.of();
        Map<Long, Long> out = new HashMap<>();
        for (Object[] row : classrooms.countMembers(list.stream().map(Classroom::getId).toList())) {
            out.put((Long) row[0], (Long) row[1]);
        }
        return out;
    }

    public ClassroomResponse toResponse(Classroom c, long studentCount) {
        User t = c.getTeacher();
        return new ClassroomResponse(c.getId(), c.getName(), c.getSubject() != null ? c.getSubject() : "", c.getJoinCode(),
                c.isActive(), studentCount, t.getId(), t.getName(), c.getCreatedAt());
    }
}
