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

public interface ClassroomRepository extends JpaRepository<Classroom, Long> {
    boolean existsByJoinCode(String joinCode);

    @EntityGraph(attributePaths = "teacher")
    Optional<Classroom> findByJoinCode(String joinCode);

    Optional<Classroom> findByIdAndInstitutionId(Long id, Long institutionId);
    Optional<Classroom> findByIdAndTeacherId(Long id, Long teacherId);

    Page<Classroom> findByTeacherId(Long teacherId, Pageable pageable);
    Page<Classroom> findByInstitutionId(Long institutionId, Pageable pageable);

    List<Classroom> findByIdInAndInstitutionId(Collection<Long> ids, Long institutionId);
    List<Classroom> findByIdInAndTeacherId(Collection<Long> ids, Long teacherId);

    /** Student counts for many classrooms in one query (avoids N+1 on listings). */
    @Query("select m.classroom.id, count(m) from ClassroomMembership m where m.classroom.id in :ids group by m.classroom.id")
    List<Object[]> countMembers(@Param("ids") Collection<Long> ids);
}
