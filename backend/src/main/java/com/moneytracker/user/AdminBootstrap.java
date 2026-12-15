package com.moneytracker.user;

import com.moneytracker.common.security.AppSecurityProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** At startup, gives ADMIN to existing accounts listed in {@code app.security.admin-emails}. */
@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);

    private final AppSecurityProperties props;
    private final UserRepository users;
    private final RoleRepository roles;

    AdminBootstrap(AppSecurityProperties props, UserRepository users, RoleRepository roles) {
        this.props = props;
        this.users = users;
        this.roles = roles;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (props.adminEmails().isEmpty()) {
            return;
        }
        Role admin = roles.findByName(Role.ADMIN).orElseThrow();
        for (String email : props.adminEmails()) {
            users.findActiveByEmail(email).ifPresent(u -> {
                if (u.getRoles().add(admin)) {
                    u.bumpTokenVersion();
                    log.info("Granted ADMIN to {}", email);
                }
            });
        }
    }
}
