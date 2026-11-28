package com.kyro.repository;

import com.kyro.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    default Optional<User> findByEmail(String email) { return findByEmailIgnoreCase(email); }
    List<User> findAllByEmailIgnoreCase(String email);
    long countByEmailIgnoreCase(String email);
    Optional<User> findByEmailIgnoreCaseAndInstitutionId(String email, Long institutionId);
    default Optional<User> findByEmailAndInstitutionId(String email, Long instId) { return findByEmailIgnoreCaseAndInstitutionId(email, instId); }
    Optional<User> findByEmailIgnoreCaseAndInstitutionIdAndRole(String email, Long institutionId, String role);
    List<User> findByInstitutionId(Long institutionId);
}
