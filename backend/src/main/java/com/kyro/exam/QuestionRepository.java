package com.kyro.exam;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    /** Questions + options in one query (options are a bag, questions are distinct). */
    @Query("select distinct q from Question q left join fetch q.options where q.examination.id = :examId order by q.orderIndex")
    List<Question> findWithOptions(@Param("examId") Long examId);

    List<Question> findByExaminationIdOrderByOrderIndexAsc(Long examId);
    Optional<Question> findByIdAndExaminationId(Long id, Long examId);
    long countByExaminationId(Long examId);
}
