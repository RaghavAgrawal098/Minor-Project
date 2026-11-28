package com.kyro.service;

import com.kyro.model.Classroom;
import com.kyro.model.ClassroomMembership;
import com.kyro.model.User;
import com.kyro.repository.ClassroomMembershipRepository;
import com.kyro.repository.ClassroomRepository;
import com.kyro.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ClassroomService {

    private static final String CODE_ALPHABET = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
    private static final int CODE_LENGTH = 7;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ClassroomRepository classroomRepository;
    private final ClassroomMembershipRepository membershipRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public String generateJoinCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            if (classroomRepository.findByJoinCode(code).isEmpty()) {
                return code;
            }
        }
        throw new RuntimeException("Could not generate a unique classroom join code.");
    }

    public record BulkImportResult(List<String> added, List<String> alreadyMember, List<String> notFound) {
        public int addedCount() { return added != null ? added.size() : 0; }
        public List<String> alreadyMembers() { return alreadyMember != null ? alreadyMember : List.of(); }
        public List<String> unmatchedEmails() { return notFound != null ? notFound : List.of(); }
    }

    public Classroom createClassroom(User teacher, String name, String subject) {
        return classroomRepository.save(new Classroom(teacher.getInstitutionId(), teacher, name, subject, generateJoinCode()));
    }
    public String regenerateJoinCode(Classroom c) {
        c.setJoinCode(generateJoinCode());
        return classroomRepository.save(c).getJoinCode();
    }
    public ClassroomMembership addMember(Classroom c, User student, String addedBy) {
        return membershipRepository.save(new ClassroomMembership(c, student, addedBy));
    }
    public Classroom joinByCode(String code, User student) {
        Classroom c = classroomRepository.findByJoinCode(code)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND, "Classroom not found"));
        if (!c.isActive()) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Classroom is archived");
        if (membershipRepository.findByClassroomIdAndStudentId(c.getId(), student.getId()).isEmpty()) {
            addMember(c, student, ClassroomMembership.ADDED_BY_JOIN_CODE);
            auditService.logAction(AuditService.CLASSROOM_JOINED, student.getId(), false, c.getInstitutionId(), "classroom", c.getId(), null);
        }
        return c;
    }
    public Set<Long> getEnrolledClassroomIds(Long studentId) {
        return membershipRepository.findByStudentId(studentId).stream().map(m -> m.getClassroom().getId()).collect(java.util.stream.Collectors.toSet());
    }
    public List<ClassroomMembership> getStudentMemberships(Long studentId) {
        return membershipRepository.findByStudentId(studentId);
    }

    public BulkImportResult importStudentsFromCsv(Classroom classroom, InputStream csvStream, Long actorTeacherId) throws Exception {
        return bulkImportStudents(classroom, csvStream, actorTeacherId);
    }

    @Transactional
    public BulkImportResult bulkImportStudents(Classroom classroom, InputStream csvStream, Long actorTeacherId) throws Exception {
        List<String> emails = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(csvStream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split(",");
                if (parts.length > 0) {
                    String candidate = parts[0].trim().replace("\"", "");
                    if (candidate.equalsIgnoreCase("email") ||
                            candidate.equalsIgnoreCase("e-mail") ||
                            candidate.equalsIgnoreCase("student email") ||
                            candidate.equalsIgnoreCase("student_email")) {
                        continue;
                    }
                    if (!candidate.isEmpty()) {
                        emails.add(candidate.toLowerCase());
                    }
                }
            }
        }

        if (emails.isEmpty()) {
            return new BulkImportResult(List.of(), List.of(), List.of());
        }

        // De-dupe, preserve order
        Set<String> seen = new LinkedHashSet<>(emails);
        List<String> added = new ArrayList<>();
        List<String> alreadyMember = new ArrayList<>();
        List<String> notFound = new ArrayList<>();

        for (String email : seen) {
            Optional<User> studentOpt = userRepository.findByEmailIgnoreCaseAndInstitutionIdAndRole(
                    email, classroom.getInstitutionId(), User.ROLE_STUDENT);

            if (studentOpt.isEmpty()) {
                notFound.add(email);
                continue;
            }

            User student = studentOpt.get();
            Optional<ClassroomMembership> existing = membershipRepository.findByClassroomIdAndStudentId(
                    classroom.getId(), student.getId());

            if (existing.isPresent()) {
                alreadyMember.add(email);
                continue;
            }

            ClassroomMembership membership = new ClassroomMembership(classroom, student, ClassroomMembership.ADDED_BY_TEACHER);
            membershipRepository.save(membership);
            added.add(email);
        }

        if (!added.isEmpty()) {
            auditService.logAction(AuditService.CLASSROOM_STUDENTS_IMPORTED, actorTeacherId, false,
                    classroom.getInstitutionId(), "classroom", classroom.getId(), null);
        }

        return new BulkImportResult(added, alreadyMember, notFound);
    }
}
