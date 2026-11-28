package com.kyro.repository;

import com.kyro.model.ClassroomMembership;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClassroomMembershipRepository extends JpaRepository<ClassroomMembership, Long> {
    Optional<ClassroomMembership> findByClassroomIdAndStudentId(Long classroomId, Long studentId);
    List<ClassroomMembership> findByStudentId(Long studentId);
    List<ClassroomMembership> findByClassroomId(Long classroomId);
    long countByClassroomId(Long classroomId);

    @Query("SELECT m.classroom.id FROM ClassroomMembership m WHERE m.student.id = :studentId")
    List<Long> findClassroomIdsByStudentId(@Param("studentId") Long studentId);
}
