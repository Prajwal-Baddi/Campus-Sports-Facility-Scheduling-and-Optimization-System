package com.campus.scheduling.engine.dbms.service;

import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.DuplicateResourceException;
import com.campus.scheduling.common.exception.ResourceNotFoundException;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.repository.UserRepository;

/**
 * E4 data access for users.
 */
@Service
@Transactional(readOnly = true)
public class UserDataService {

    private static final String EMAIL_CONSTRAINT = "uq_users_email";

    private final UserRepository userRepository;

    public UserDataService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User getById(Long id) {
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    public Optional<User> findByEmail(String email) {
        return userRepository.findByEmail(User.normalizeEmail(email));
    }

    public boolean existsByEmail(String email) {
        return userRepository.existsByEmail(User.normalizeEmail(email));
    }

    public boolean existsByRole(Role role) {
        return userRepository.existsByRole(role);
    }

    /**
     * Creates a user with an already-hashed password.
     *
     * @throws DuplicateResourceException if the email is already registered
     */
    @Transactional
    public User create(String name, String email, String passwordHash, Role role) {
        String normalizedEmail = User.normalizeEmail(email);
        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new DuplicateResourceException("An account with this email already exists.");
        }
        try {
            return userRepository.saveAndFlush(new User(name.trim(), normalizedEmail, passwordHash, role));
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.involves(ex, EMAIL_CONSTRAINT)) {
                throw new DuplicateResourceException("An account with this email already exists.");
            }
            throw ex;
        }
    }
}