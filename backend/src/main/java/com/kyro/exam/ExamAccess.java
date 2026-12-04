package com.kyro.exam;

import com.kyro.classroom.ClassroomService;
import com.kyro.common.ApiException;
import com.kyro.security.SessionUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Optional;
import java.util.Set;

/**
 * Central ownership rules (IDOR defence). Every lookup is scoped: teachers -> own exams, admins -> own institution,
 * students -> published/closed exams of their institution that are open to them. Anything else is a 404.
 */
@Component
@RequiredArgsConstructor
public class ExamAccess {

    private final ExaminationRepository exams;
    private final ClassroomService classroomService;

    public Examination managed(Long id, SessionUser me) {
        Optional<Examination> e = me.isAdmin() ? exams.findByIdAndInstitutionId(id, me.institutionId())
                : me.isTeacher() ? exams.findByIdAndTeacherId(id, me.id()) : Optional.empty();
        return e.orElseThrow(() -> ApiException.notFound("Exam"));
    }

    public Examination visibleToStudent(Long id, SessionUser me) {
        return exams.findVisibleForStudent(id, me.institutionId(), studentClassroomIds(me))
                .orElseThrow(() -> ApiException.notFound("Exam"));
    }

    public Collection<Long> studentClassroomIds(SessionUser me) {
        Set<Long> ids = classroomService.enrolledClassroomIds(me.id());
        return ids.isEmpty() ? Set.of(-1L) : ids;
    }
}
