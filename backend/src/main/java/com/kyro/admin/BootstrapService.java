package com.kyro.admin;

import com.kyro.audit.AuditService;
import com.kyro.auth.User;
import com.kyro.auth.UserRepository;
import com.kyro.common.Texts;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first institution + admin from env (ADMIN_NAME/EMAIL/PASSWORD, INSTITUTION_NAME) exactly once.
 * No demo data is ever seeded. Idempotent: if the admin email exists nothing happens.
 */
@Slf4j
@Service
public class BootstrapService implements ApplicationRunner {

    private final InstitutionRepository institutions;
    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final String adminName, adminEmail, adminPassword, institutionName;

    public BootstrapService(InstitutionRepository institutions, UserRepository users, PasswordEncoder passwordEncoder, AuditService audit,
                            @Value("${ADMIN_NAME:}") String adminName, @Value("${ADMIN_EMAIL:}") String adminEmail,
                            @Value("${ADMIN_PASSWORD:}") String adminPassword, @Value("${INSTITUTION_NAME:}") String institutionName) {
        this.institutions = institutions;
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
        this.institutionName = institutionName;
    }

    @Override
    public void run(ApplicationArguments args) {
        bootstrap(adminName, adminEmail, adminPassword, institutionName);
    }

    @Transactional
    public User bootstrap(String name, String email, String password, String instName) {
        if (Texts.trimToNull(name) == null || Texts.trimToNull(email) == null || Texts.trimToNull(password) == null) {
            log.info("bootstrap: ADMIN_NAME/ADMIN_EMAIL/ADMIN_PASSWORD not set; skipping admin bootstrap.");
            return null;
        }
        String clean = Texts.normalizeEmail(email);
        if (users.findByEmailIgnoreCase(clean).isPresent()) {
            log.info("bootstrap: admin {} already exists; nothing to do.", clean);
            return null;
        }
        if (Texts.trimToNull(instName) == null) {
            log.warn("bootstrap: INSTITUTION_NAME is not set; refusing to create an admin without a real institution.");
            return null;
        }
        Institution inst = institutions.save(new Institution(instName.trim()));
        User admin = new User(inst.getId(), name.trim(), clean, User.ROLE_ADMIN);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin = users.save(admin);
        audit.log(AuditService.ADMIN_BOOTSTRAPPED, admin.getId(), inst.getId(), "user", admin.getId());
        log.info("bootstrap: created institution '{}' and admin {}", inst.getName(), clean);
        return admin;
    }
}
