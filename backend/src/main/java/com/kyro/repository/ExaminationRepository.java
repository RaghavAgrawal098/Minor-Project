package com.kyro.repository;

import com.kyro.model.Examination;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ExaminationRepository extends JpaRepository<Examination, Long> {

    Page<Examination> findByTeacherIdOrderByCreatedAtDesc(Long teacherId, Pageable pageable);
    Page<Examination> findByInstitutionIdOrderByCreatedAtDesc(Long institutionId, Pageable pageable);

    List<Examination> findTop5ByTeacherIdOrderByCreatedAtDesc(Long teacherId);
    List<Examination> findTop5ByInstitutionIdOrderByCreatedAtDesc(Long institutionId);

    List<Examination> findByClassroomIdOrderByCreatedAtDesc(Long classroomId);

    Optional<Examination> findByIdAndTeacherId(Long id, Long teacherId);
    Optional<Examination> findByIdAndInstitutionId(Long id, Long institutionId);

    @Query("SELECT e FROM Examination e WHERE e.institutionId = :institutionId AND e.status IN :statuses " +
            "AND (e.classroom.id IS NULL OR e.classroom.id IN :classroomIds) ORDER BY e.startsAt DESC")
    List<Examination> findVisibleExams(@Param("institutionId") Long institutionId,
                                       @Param("statuses") Collection<String> statuses,
                                       @Param("classroomIds") Collection<Long> classroomIds);

    @Query("SELECT e FROM Examination e WHERE e.institutionId = :institutionId AND e.status = 'published' " +
            "AND (e.classroom.id IS NULL OR e.classroom.id IN :classroomIds) ORDER BY e.startsAt ASC")
    List<Examination> findTop5VisiblePublished(@Param("institutionId") Long institutionId,
                                                @Param("classroomIds") Collection<Long> classroomIds,
                                                Pageable pageable);

    @Query("SELECT e FROM Examination e WHERE e.id = :id AND e.institutionId = :institutionId " +
            "AND e.status IN ('published', 'closed') " +
            "AND (e.classroom.id IS NULL OR e.classroom.id IN :classroomIds)")
    Optional<Examination> findVisibleExamById(@Param("id") Long id,
                                             @Param("institutionId") Long institutionId,
                                             @Param("classroomIds") Collection<Long> classroomIds);

    default List<Examination> findVisibleForStudent(Long institutionId, Collection<Long> classroomIds) {
        return findVisibleExams(institutionId, List.of("published", "closed"), classroomIds);
    }
}
