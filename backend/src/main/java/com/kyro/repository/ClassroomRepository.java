package com.kyro.repository;

import com.kyro.model.Classroom;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    Optional<Classroom> findByJoinCode(String joinCode);
    Optional<Classroom> findByJoinCodeAndActiveTrue(String joinCode);
    Optional<Classroom> findByIdAndInstitutionId(Long id, Long institutionId);
    Optional<Classroom> findByIdAndTeacherId(Long id, Long teacherId);
    List<Classroom> findByTeacherIdOrderByCreatedAtDesc(Long teacherId);
    List<Classroom> findByInstitutionIdOrderByCreatedAtDesc(Long institutionId);
    List<Classroom> findByTeacherIdOrderByNameAsc(Long teacherId);
    List<Classroom> findByInstitutionIdOrderByNameAsc(Long institutionId);
}
