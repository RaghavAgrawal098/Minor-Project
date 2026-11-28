package com.kyro.service;

import com.kyro.model.Institution;
import com.kyro.model.User;
import com.kyro.repository.InstitutionRepository;
import com.kyro.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class BootstrapService implements ApplicationRunner {

    private final InstitutionRepository institutionRepository;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    @Value("${ADMIN_NAME:}")
    private String adminName;

    @Value("${ADMIN_EMAIL:}")
    private String adminEmail;

    @Value("${ADMIN_PASSWORD:}")
    private String adminPassword;

    @Override
    public void run(ApplicationArguments args) {
        seedInstitution("KYRO Demo Institution");
        bootstrapAdmin(adminName, adminEmail, adminPassword);
    }

    @Transactional
    public Institution seedInstitution(String name) {
        String trimmed = (name != null ? name.trim() : "KYRO Demo Institution");
        return institutionRepository.findByName(trimmed).orElseGet(() -> {
            Institution institution = new Institution(trimmed);
            Institution saved = institutionRepository.save(institution);
            log.info("Created institution: {} (id={})", saved.getName(), saved.getId());
            return saved;
        });
    }

    @Transactional
    public User bootstrapAdmin(String name, String email, String password) {
        if (name == null || name.isBlank() || email == null || email.isBlank() || password == null || password.isBlank()) {
            return null;
        }
        String cleanEmail = email.trim().toLowerCase();
        if (userRepository.findByEmailIgnoreCase(cleanEmail).isPresent()) {
            log.info("bootstrap-admin: {} already exists, skipping.", cleanEmail);
            return null;
        }

        Institution institution = institutionRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> seedInstitution("KYRO Demo Institution"));

        User admin = new User(institution.getId(), name.trim(), cleanEmail, User.ROLE_ADMIN);
        admin.setPasswordHash(passwordEncoder.encode(password));
        User saved = userRepository.save(admin);

        auditService.logAction("user.created.admin", saved.getId(), false, institution.getId(), "user", saved.getId(), null);
        log.info("Created admin account for {} (institution: {}).", cleanEmail, institution.getName());
        return saved;
    }
}
