package com.campus.scheduling.engine.wt.security;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.campus.scheduling.engine.dbms.service.UserDataService;

/**
 * Login-time user lookup by email. Spring Security converts a {@link UsernameNotFoundException}
 * into a generic bad-credentials failure, so callers cannot tell whether an email exists.
 */
@Service
public class DatabaseUserDetailsService implements UserDetailsService {

    private final UserDataService userDataService;

    public DatabaseUserDetailsService(UserDataService userDataService) {
        this.userDataService = userDataService;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        return userDataService.findByEmail(email)
                .map(AuthenticatedUser::forLogin)
                .orElseThrow(() -> new UsernameNotFoundException("Unknown user"));
    }
}