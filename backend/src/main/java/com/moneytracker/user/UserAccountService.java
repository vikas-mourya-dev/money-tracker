package com.moneytracker.user;

import java.util.Set;

import com.moneytracker.common.security.AppSecurityProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates users with their default role and preferences. */
@Service
public class UserAccountService {

    private final UserRepository users;
    private final RoleRepository roles;
    private final UserPreferencesRepository preferences;
    private final AppSecurityProperties security;

    public UserAccountService(UserRepository users, RoleRepository roles, UserPreferencesRepository preferences,
            AppSecurityProperties security) {
        this.users = users;
        this.roles = roles;
        this.preferences = preferences;
        this.security = security;
    }

    @Transactional
    public User create(String email, String fullName, String passwordHash, boolean emailVerified) {
        User user = new User(email.trim().toLowerCase(), fullName.trim());
        user.setPasswordHash(passwordHash);
        user.setEmailVerified(emailVerified);
        user.getRoles().add(roles.findByName(Role.USER).orElseThrow());
        if (security.adminEmails().contains(user.getEmail())) {
            user.getRoles().add(roles.findByName(Role.ADMIN).orElseThrow());
        }
        user = users.save(user);
        preferences.save(new UserPreferences(user.getId()));
        return user;
    }

    public Set<String> roleNames(User user) {
        return user.roleNames();
    }
}
