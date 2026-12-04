package com.kyro.auth;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {
    Optional<User> findByEmailIgnoreCase(String email);
    Optional<User> findByIdAndInstitutionId(Long id, Long institutionId);
    Optional<User> findByEmailIgnoreCaseAndInstitutionIdAndRole(String email, Long institutionId, String role);
    List<User> findByEmailInAndInstitutionIdAndRole(Collection<String> emails, Long institutionId, String role);
    long countByInstitutionIdAndRoleAndActiveTrue(Long institutionId, String role);
}
