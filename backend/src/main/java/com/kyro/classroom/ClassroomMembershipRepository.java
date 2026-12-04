package com.kyro.classroom;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface ClassroomMembershipRepository extends JpaRepository<ClassroomMembership, Long> {
    Optional<ClassroomMembership> findByClassroomIdAndStudentId(Long classroomId, Long studentId);
    boolean existsByClassroomIdAndStudentId(Long classroomId, Long studentId);

    @EntityGraph(attributePaths = "student")
    Page<ClassroomMembership> findByClassroomId(Long classroomId, Pageable pageable);

    @EntityGraph(attributePaths = {"classroom", "classroom.teacher"})
    List<ClassroomMembership> findByStudentIdOrderByJoinedAtDesc(Long studentId);

    @Query("select m.classroom.id from ClassroomMembership m where m.student.id = :studentId and m.classroom.active = true")
    Set<Long> findActiveClassroomIdsByStudentId(@Param("studentId") Long studentId);

    @Query("select m.student.id from ClassroomMembership m where m.classroom.id in :classroomIds")
    Set<Long> findStudentIdsByClassroomIds(@Param("classroomIds") Collection<Long> classroomIds);

    @Query("select m.student.id from ClassroomMembership m where m.classroom.id = :classroomId and m.student.id in :studentIds")
    Set<Long> findExistingMembers(@Param("classroomId") Long classroomId, @Param("studentIds") Collection<Long> studentIds);

    long countByClassroomId(Long classroomId);

    List<ClassroomMembership> findByStudentId(Long studentId);
}
