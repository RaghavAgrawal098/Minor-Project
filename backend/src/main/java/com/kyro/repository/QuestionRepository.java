package com.kyro.repository;

import com.kyro.model.Question;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {
    List<Question> findByExaminationIdOrderByOrderIndexAsc(Long examinationId);
    long countByExaminationId(Long examinationId);
    Optional<Question> findByIdAndExaminationId(Long id, Long examinationId);
}
