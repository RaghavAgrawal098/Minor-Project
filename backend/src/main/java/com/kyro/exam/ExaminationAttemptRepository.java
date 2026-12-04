package com.kyro.exam;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ExaminationAttemptRepository extends JpaRepository<ExaminationAttempt, Long> {

    Optional<ExaminationAttempt> findByExaminationIdAndStudentId(Long examId, Long studentId);

    /** One query for all of a student's attempts in the listed exams (fixes the old per-exam N+1). */
    @Query("select a from ExaminationAttempt a where a.student.id = :studentId and a.examination.id in :examIds")
    List<ExaminationAttempt> findForStudent(@Param("studentId") Long studentId, @Param("examIds") Collection<Long> examIds);

    @EntityGraph(attributePaths = "student")
    Page<ExaminationAttempt> findByExaminationId(Long examId, Pageable pageable);

    @EntityGraph(attributePaths = "student")
    List<ExaminationAttempt> findAllByExaminationId(Long examId);

    long countByExaminationId(Long examId);

    @Query("select a.id from ExaminationAttempt a where a.status = 'in_progress' and a.deadlineAt <= :now")
    List<Long> findExpiredInProgressIds(@Param("now") OffsetDateTime now);
}
