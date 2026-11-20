package com.campus.scheduling.engine.wt.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.UserDataService;

/**
 * Startup bootstrap of the first system administrator (E1).
 *
 * <p>Runs only when {@code BOOTSTRAP_ADMIN_EMAIL} and {@code BOOTSTRAP_ADMIN_PASSWORD} are both set
 * and no {@code SYSTEM_ADMIN} exists. Remove the variables after the first successful start.</p>
 */
@Component
public class BootstrapAdminInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminInitializer.class);

    static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_PASSWORD_LENGTH = 72;

    private final UserDataService userDataService;
    private final AuditService auditService;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate transactionTemplate;
    private final String name;
    private final String email;
    private final String password;

    public BootstrapAdminInitializer(UserDataService userDataService,
                                     AuditService auditService,
                                     PasswordEncoder passwordEncoder,
                                     PlatformTransactionManager transactionManager,
                                     @Value("${BOOTSTRAP_ADMIN_NAME:System Administrator}") String name,
                                     @Value("${BOOTSTRAP_ADMIN_EMAIL:}") String email,
                                     @Value("${BOOTSTRAP_ADMIN_PASSWORD:}") String password) {
        this.userDataService = userDataService;
        this.auditService = auditService;
        this.passwordEncoder = passwordEncoder;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.name = name;
        this.email = email;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        boolean emailGiven = !email.isBlank();
        boolean passwordGiven = !password.isBlank();
        if (!emailGiven && !passwordGiven) {
            return;
        }
        if (!emailGiven || !passwordGiven) {
            log.warn("Bootstrap admin skipped: both BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD are required.");
            return;
        }
        if (!email.contains("@") || name.isBlank()) {
            log.warn("Bootstrap admin skipped: the configured email or name is not valid.");
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH || password.length() > MAX_PASSWORD_LENGTH) {
            log.warn("Bootstrap admin skipped: the password must be {} to {} characters long.",
                    MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH);
            return;
        }

        try {
            if (userDataService.existsByRole(Role.SYSTEM_ADMIN)) {
                log.info("Bootstrap admin skipped: a system administrator already exists. "
                        + "Remove BOOTSTRAP_ADMIN_* from the environment.");
                return;
            }
            if (userDataService.existsByEmail(email)) {
                log.warn("Bootstrap admin skipped: the configured email is already registered to another account.");
                return;
            }
            String hash = passwordEncoder.encode(password);
            Long createdId = transactionTemplate.execute(status -> {
                User admin = userDataService.create(name, email, hash, Role.SYSTEM_ADMIN);
                auditService.record(null, AuditAction.USER_REGISTERED, AuditLog.ENTITY_USER, admin.getId(),
                        "Bootstrap system administrator created from environment configuration.", null);
                return admin.getId();
            });
            log.info("Bootstrap system administrator created (user id {}). "
                    + "Remove BOOTSTRAP_ADMIN_* from the environment.", createdId);
        } catch (RuntimeException ex) {
            log.error("Bootstrap admin could not be created: {}", ex.getClass().getSimpleName());
        }
    }
}