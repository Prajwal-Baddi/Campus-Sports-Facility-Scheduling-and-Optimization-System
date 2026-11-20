package com.campus.scheduling.engine.wt.security;

import java.io.IOException;
import java.util.Optional;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.web.filter.OncePerRequestFilter;

import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.UserDataService;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Bearer-token authentication (E1). On every request with a valid token the user is reloaded from
 * the database, so deactivated accounts and role changes take effect immediately.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final int MAX_TOKEN_LENGTH = 4096;

    private final JwtService jwtService;
    private final UserDataService userDataService;

    public JwtAuthenticationFilter(JwtService jwtService, UserDataService userDataService) {
        this.jwtService = jwtService;
        this.userDataService = userDataService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header != null && SecurityContextHolder.getContext().getAuthentication() == null) {
            String token = extractBearerToken(header);
            if (token != null) {
                authenticate(token, request);
            }
        }
        filterChain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        Optional<Long> userId = jwtService.parseUserId(token);
        if (userId.isEmpty()) {
            return;
        }
        User user;
        try {
            user = userDataService.getById(userId.get());
        } catch (ResourceNotFoundException ex) {
            return;
        }
        if (!user.isActive()) {
            return;
        }
        AuthenticatedUser principal = AuthenticatedUser.forRequest(user);
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
    }

    private static String extractBearerToken(String header) {
        if (header.length() <= BEARER_PREFIX.length()
                || !header.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        return (token.isEmpty() || token.length() > MAX_TOKEN_LENGTH) ? null : token;
    }
}