package com.campus.scheduling.engine.wt.service;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.campus.scheduling.common.enums.AuditAction;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.InvalidCredentialsException;
import com.campus.scheduling.common.exception.OperationNotPermittedException;
import com.campus.scheduling.common.validation.StrongPasswordValidator;
import com.campus.scheduling.engine.dbms.entity.AuditLog;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.AuditService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.os.transaction.TransactionalExecutor;
import com.campus.scheduling.engine.wt.dto.AuthResponse;
import com.campus.scheduling.engine.wt.dto.LoginRequest;
import com.campus.scheduling.engine.wt.dto.RegisterRequest;
import com.campus.scheduling.engine.wt.dto.UserResponse;
import com.campus.scheduling.engine.wt.security.AuthenticatedUser;
import com.campus.scheduling.engine.wt.security.JwtService;

/**
 * E1 authentication service: registration and login.
 */
@Service
public class AuthService {

    private final UserDataService userDataService;
    private final AuditService auditService;
    private final TransactionalExecutor executor;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public AuthService(UserDataService userDataService,
                       AuditService auditService,
                       TransactionalExecutor executor,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager,
                       JwtService jwtService) {
        this.userDataService = userDataService;
        this.auditService = auditService;
        this.executor = executor;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    /**
     * Registers a Student or Others account based on the registered email domain.
     *
     * @throws OperationNotPermittedException                                      privileged role requested (403)
     * @throws com.campus.scheduling.common.exception.DuplicateResourceException email already registered (409)
     */
    public UserResponse register(RegisterRequest request) {
        if (request.role() != null && request.role() != Role.STUDENT && request.role() != Role.OTHERS) {
            throw new OperationNotPermittedException("This role cannot be requested through registration.");
        }
        // Hash outside the transaction: it is deliberately slow and must not be repeated on retry.
        String passwordHash = passwordEncoder.encode(request.password());

        Role role = User.roleForEmail(request.email());
        return executor.execute("auth.register", () -> {
            User user = userDataService.create(request.name(), request.email(), passwordHash, role);
            auditService.record(user.getId(), AuditAction.USER_REGISTERED, AuditLog.ENTITY_USER,
                    user.getId(), null, auditService.toMetadata(Map.of("role", role.name())));
            return UserResponse.from(user);
        });
    }

    public UserResponse currentUser(Long userId) {
        return UserResponse.from(userDataService.getById(userId));
    }

    /**
     * Verifies the credentials and issues a token.
     *
     * @throws InvalidCredentialsException for any failure: unknown email, wrong password, disabled account (401)
     */
    public AuthResponse login(LoginRequest request) {
        if (request.password().getBytes(StandardCharsets.UTF_8).length > StrongPasswordValidator.MAX_BYTES) {
            throw new InvalidCredentialsException();
        }
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(request.email().trim(), request.password()));
        } catch (AuthenticationException ex) {
            throw new InvalidCredentialsException();
        }
        if (!(authentication.getPrincipal() instanceof AuthenticatedUser principal)) {
            throw new InvalidCredentialsException();
        }
        User user = userDataService.getById(principal.id());
        JwtService.IssuedToken issued = jwtService.issue(user.getId());
        return AuthResponse.bearer(issued.token(), issued.expiresAt(), UserResponse.from(user));
    }
}