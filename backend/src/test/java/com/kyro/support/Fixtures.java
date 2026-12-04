package com.kyro.support;

import com.kyro.admin.Institution;
import com.kyro.admin.InstitutionRepository;
import com.kyro.admin.InviteCode;
import com.kyro.admin.InviteCodeRepository;
import com.kyro.auth.User;
import com.kyro.auth.UserRepository;
import com.kyro.classroom.Classroom;
import com.kyro.classroom.ClassroomMembership;
import com.kyro.classroom.ClassroomMembershipRepository;
import com.kyro.classroom.ClassroomRepository;
import com.kyro.common.Texts;
import com.kyro.exam.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;

/** Builds test data directly through repositories. Every call creates unique emails/codes. */
@Component
public class Fixtures {

    public static final String PASSWORD = "correct-horse-42-battery";
    private static final AtomicInteger SEQ = new AtomicInteger();

    private final InstitutionRepository institutions;
    private final UserRepository users;
    private final ClassroomRepository classrooms;
    private final ClassroomMembershipRepository memberships;
    private final ExaminationRepository exams;
    private final QuestionRepository questions;
    private final PasswordEncoder encoder;
    private final InviteCodeRepository inviteCodes;
    private String cachedHash;

    public Fixtures(InstitutionRepository institutions, UserRepository users, ClassroomRepository classrooms,
                    ClassroomMembershipRepository memberships, ExaminationRepository exams, QuestionRepository questions, PasswordEncoder encoder,
                    InviteCodeRepository inviteCodes) {
        this.inviteCodes = inviteCodes;
        this.institutions = institutions;
        this.users = users;
        this.classrooms = classrooms;
        this.memberships = memberships;
        this.exams = exams;
        this.questions = questions;
        this.encoder = encoder;
    }

    public static int next() { return SEQ.incrementAndGet(); }

    public Institution institution() {
        return institutions.save(new Institution("Institution " + next()));
    }

    public User user(Institution inst, String role) {
        return user(inst, role, role + next() + "@example.test");
    }

    public User user(Institution inst, String role, String email) {
        User u = new User(inst.getId(), "User " + next(), email, role);
        if (cachedHash == null) cachedHash = encoder.encode(PASSWORD);
        u.setPasswordHash(cachedHash);
        prepare(u);
        return users.save(u);
    }

    /** Test users are verified and approved unless a test changes that. */
    protected void prepare(User u) {
        u.setEmailVerifiedAt(OffsetDateTime.now(ZoneOffset.UTC));
        u.setApprovalStatus(User.APPROVED);
    }

    public InviteCode invite(Institution inst, String role) {
        InviteCode c = new InviteCode();
        c.setInstitutionId(inst.getId());
        c.setRole(role);
        c.setCode((role.equals(User.ROLE_TEACHER) ? "T-" : "S-") + Texts.randomCode(10));
        c.setCreatedAt(OffsetDateTime.now(ZoneOffset.UTC));
        return inviteCodes.save(c);
    }

    public User save(User u) {
        return users.save(u);
    }

    public User reload(User u) {
        return users.findById(u.getId()).orElseThrow();
    }

    public User teacher(Institution inst) { return user(inst, User.ROLE_TEACHER); }
    public User student(Institution inst) { return user(inst, User.ROLE_STUDENT); }
    public User admin(Institution inst) { return user(inst, User.ROLE_ADMIN); }

    public Classroom classroom(User teacher) {
        return classrooms.save(new Classroom(teacher.getInstitutionId(), teacher, "Class " + next(), "General", Texts.randomCode(7)));
    }

    public void enroll(Classroom c, User student) {
        memberships.save(new ClassroomMembership(c, student, ClassroomMembership.ADDED_BY_TEACHER));
    }

    public Examination exam(User teacher, Classroom classroom, String status) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Examination e = new Examination();
        e.setInstitutionId(teacher.getInstitutionId());
        e.setTeacher(teacher);
        e.setClassroom(classroom);
        e.setTitle("Exam " + next());
        e.setStatus(status);
        e.setDurationMinutes(30);
        e.setPassingMarks(BigDecimal.ZERO);
        e.setStartsAt(now.minusMinutes(10));
        e.setEndsAt(now.plusHours(2));
        return exams.save(e);
    }

    /** Single-correct MCQ; correctIndex selects the right option. */
    @Transactional
    public Question mcq(Examination exam, BigDecimal marks, int correctIndex, String... options) {
        Examination e = exams.findById(exam.getId()).orElseThrow();
        Question q = new Question();
        q.setExamination(e);
        q.setText("Question " + next());
        q.setMarks(marks);
        q.setOrderIndex((int) questions.countByExaminationId(e.getId()));
        for (int i = 0; i < options.length; i++) q.getOptions().add(new AnswerOption(q, options[i], i == correctIndex, i));
        q = questions.save(q);
        e.setMaxMarks(e.getMaxMarks().add(marks));
        return q;
    }
}
