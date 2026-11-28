package com.kyro.support;

import com.kyro.model.*;
import com.kyro.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class TestSupport {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private InstitutionRepository institutionRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private ClassroomRepository classroomRepository;
    @Autowired
    private ExaminationRepository examinationRepository;
    @Autowired
    private ClassroomMembershipRepository membershipRepository;
    @Autowired
    private QuestionRepository questionRepository;

    public String extractCsrf(MockHttpSession session, String pageUrl) throws Exception {
        String body = mockMvc.perform(MockMvcRequestBuilders.get(pageUrl).session(session))
                .andReturn().getResponse().getContentAsString();
        Matcher m1 = Pattern.compile("name=[\"']csrf_token[\"'][^>]*value=[\"']([^\"']+)[\"']").matcher(body);
        if (m1.find()) return m1.group(1);
        Matcher m2 = Pattern.compile("name=[\"']csrf-token[\"']\\s+content=[\"']([^\"']+)[\"']").matcher(body);
        if (m2.find()) return m2.group(1);
        return "mock-token";
    }

    public ResultActions postForm(String path, Map<String, String> data, MockHttpSession session) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.post(path).session(session);
        if (data != null) data.forEach(b::param);
        return mockMvc.perform(b);
    }

    public ResultActions postJson(String path, String json, MockHttpSession session, String token) throws Exception {
        MockHttpServletRequestBuilder b = MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json)
                .session(session);
        if (token != null) b.header("X-CSRFToken", token);
        return mockMvc.perform(b);
    }

    public ResultActions get(String path, MockHttpSession session) throws Exception {
        return mockMvc.perform(MockMvcRequestBuilders.get(path).session(session));
    }

    public Institution findOrCreateInstitution() {
        return institutionRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> institutionRepository.save(new Institution("Test Institution")));
    }

    public User createUser(String name, String email, String role, String rawPassword, boolean active) {
        Institution inst = findOrCreateInstitution();
        User u = new User(inst.getId(), name, email.trim().toLowerCase(), role);
        u.setActive(active);
        u.setPasswordHash(passwordEncoder.encode(rawPassword));
        return userRepository.save(u);
    }

    public Classroom createClassroom(User teacher, String name, String code) {
        Classroom c = new Classroom(teacher.getInstitutionId(), teacher, name, "General", code);
        return classroomRepository.save(c);
    }

    public Examination createExam(User teacher, String title, String status, int duration, BigDecimal passing) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        Examination e = new Examination();
        e.setInstitutionId(teacher.getInstitutionId());
        e.setTeacher(teacher);
        e.setTitle(title);
        e.setStatus(status);
        e.setDurationMinutes(duration);
        e.setPassingMarks(passing);
        e.setStartsAt(now.minusMinutes(10));
        e.setEndsAt(now.plusHours(2));
        return examinationRepository.save(e);
    }

    public Examination attachClassroom(Examination exam, Classroom classroom) {
        exam.setClassroom(classroom);
        return examinationRepository.save(exam);
    }

    public void enroll(Classroom classroom, User student) {
        membershipRepository.save(new ClassroomMembership(classroom, student, ClassroomMembership.ADDED_BY_TEACHER));
    }

    /** Adds a question with options; correctIndex selects which option (0-based) is marked correct. */
    public Question addQuestion(Examination exam, String text, BigDecimal marks, int correctIndex, String... optionTexts) {
        Question q = new Question(exam, text, marks, exam.getQuestions().size());
        for (int i = 0; i < optionTexts.length; i++) {
            q.getOptions().add(new AnswerOption(q, optionTexts[i], i == correctIndex, i));
        }
        Question saved = questionRepository.save(q);
        exam.getQuestions().add(saved);
        examinationRepository.save(exam);
        return saved;
    }
}
