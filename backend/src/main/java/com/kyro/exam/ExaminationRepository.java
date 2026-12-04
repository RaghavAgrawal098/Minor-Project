package com.kyro.exam;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ExaminationRepository extends JpaRepository<Examination, Long> {

    Page<Examination> findByTeacherId(Long teacherId, Pageable pageable);
    Page<Examination> findByInstitutionId(Long institutionId, Pageable pageable);

    Optional<Examination> findByIdAndTeacherId(Long id, Long teacherId);
    Optional<Examination> findByIdAndInstitutionId(Long id, Long institutionId);

    @Query("select e from Examination e where e.institutionId = :inst and e.status in ('published','closed') " +
            "and (e.classroom is null or e.classroom.id in :classroomIds)")
    Page<Examination> findVisibleForStudent(@Param("inst") Long institutionId, @Param("classroomIds") Collection<Long> classroomIds, Pageable pageable);

    @Query("select e from Examination e where e.id = :id and e.institutionId = :inst and e.status in ('published','closed') " +
            "and (e.classroom is null or e.classroom.id in :classroomIds)")
    Optional<Examination> findVisibleForStudent(@Param("id") Long id, @Param("inst") Long institutionId, @Param("classroomIds") Collection<Long> classroomIds);

    @Query("select q.examination.id, count(q) from Question q where q.examination.id in :ids group by q.examination.id")
    List<Object[]> countQuestions(@Param("ids") Collection<Long> ids);
}
