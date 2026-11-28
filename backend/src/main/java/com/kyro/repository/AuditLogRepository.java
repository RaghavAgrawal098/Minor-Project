package com.kyro.repository;

import com.kyro.model.AuditLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByAction(String action);
    long countByAction(String action);
    Optional<AuditLog> findFirstByAction(String action);
    List<AuditLog> findAllByOrderByCreatedAtDesc();
}
