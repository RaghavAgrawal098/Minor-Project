package com.kyro.admin;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface InviteCodeRepository extends JpaRepository<InviteCode, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from InviteCode c where c.code = :code")
    Optional<InviteCode> findForUpdate(@Param("code") String code);

    List<InviteCode> findByInstitutionIdOrderByCreatedAtDesc(Long institutionId);

    List<InviteCode> findByInstitutionIdAndRoleAndActiveTrue(Long institutionId, String role);

    Optional<InviteCode> findByIdAndInstitutionId(Long id, Long institutionId);

    boolean existsByCode(String code);
}
