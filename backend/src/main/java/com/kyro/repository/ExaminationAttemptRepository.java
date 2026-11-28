package com.kyro.repository;

import com.kyro.model.ExaminationAttempt;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExaminationAttemptRepository extends JpaRepository<ExaminationAttempt, Long> {
    Optional<ExaminationAttempt> findByExaminationIdAndStudentId(Long examinationId, Long studentId);
    List<ExaminationAttempt> findByStudentId(Long studentId);
    List<ExaminationAttempt> findByExaminationId(Long examinationId);
    Page<ExaminationAttempt> findByExaminationIdOrderByCreatedAtDesc(Long examinationId, Pageable pageable);
    Page<ExaminationAttempt> findByExaminationIdOrderByStartedAtDesc(Long examinationId, Pageable pageable);
    long countByExaminationId(Long examinationId);
}
