package com.campus.scheduling.engine.dbms.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.entity.User;

public interface UserRepository extends JpaRepository<User, Long> {

    /** @param email normalized (trimmed, lower-cased) email */
    Optional<User> findByEmail(String email);

    /** @param email normalized (trimmed, lower-cased) email */
    boolean existsByEmail(String email);

    boolean existsByRole(Role role);
}