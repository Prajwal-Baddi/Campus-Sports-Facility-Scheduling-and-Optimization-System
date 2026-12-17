
package com.campus.scheduling.engine.dbms.entity;

import java.util.Locale;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.campus.scheduling.common.enums.Role;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Application user (E4).
 *
 * The password is stored only as a hash and is never exposed through DTOs.
 *
 * Email verification is required before a user can receive the
 * institutional email-domain priority bonus.
 *
 * This class deliberately has no toString() implementation to prevent
 * accidental exposure of password hashes.
 */
@Entity
@Table(name = "users")
public class User extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    @Size(max = 100)
    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @NotBlank
    @Email
    @Size(max = 255)
    @Column(name = "email", nullable = false, length = 255)
    private String email;

    @NotBlank
    @Size(max = 255)
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @NotNull
    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(name = "role", nullable = false, length = 30)
    private Role role;

    @Column(name = "faculty_approved", nullable = false)
    private boolean facultyApproved;

    @Column(name = "active", nullable = false)
    private boolean active = true;

    /**
     * Indicates whether the user has verified ownership of their
     * registered email address.
     *
     * Defaults to false for all newly created accounts.
     */
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = false;

    protected User() {
        // Required by JPA.
    }

    public User(String name, String email, String passwordHash, Role role) {
        this.name = name;
        this.email = normalizeEmail(email);
        this.passwordHash = passwordHash;
        this.role = role;
        this.facultyApproved = role == Role.FACULTY_STAFF;
        this.active = true;
        this.emailVerified = false;
    }

    /**
     * Canonical email format used for storage and lookup.
     *
     * Removes surrounding whitespace and converts the address
     * to lowercase using a locale-independent conversion.
     */
    public static String normalizeEmail(String rawEmail) {
        return rawEmail == null
                ? null
                : rawEmail.trim().toLowerCase(Locale.ROOT);
    }

    @PrePersist
    @PreUpdate
    void normalizeBeforeSave() {
        this.email = normalizeEmail(this.email);
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    /**
     * Changing the email address invalidates the previous verification.
     *
     * Setting the same normalized email preserves verification status.
     */
    public void setEmail(String email) {
        String normalizedEmail = normalizeEmail(email);

        if (!java.util.Objects.equals(this.email, normalizedEmail)) {
            this.emailVerified = false;
            this.facultyApproved = false;
        }

        this.email = normalizedEmail;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** The effective role used to authorize requests. */
    public Role getRole() {
        return role == Role.FACULTY_STAFF && !facultyApproved ? roleForEmail(email) : role;
    }

    public Role getAssignedRole() {
        return role;
    }

    public boolean isFacultyApproved() {
        return facultyApproved;
    }

    public void setFacultyAccess(boolean approved) {
        if (approved) {
            role = Role.FACULTY_STAFF;
        } else if (role == Role.FACULTY_STAFF) {
            role = roleForEmail(email);
        }
        facultyApproved = approved;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public static Role roleForEmail(String email) {
        return hasInstitutionalEmail(normalizeEmail(email)) ? Role.STUDENT : Role.OTHERS;
    }

    public boolean hasInstitutionalEmail() {
        return hasInstitutionalEmail(email);
    }

    private static boolean hasInstitutionalEmail(String normalizedEmail) {
        return normalizedEmail != null && normalizedEmail.endsWith("@kletech.ac.in");
    }

    public boolean hasVerifiedInstitutionalEmail() {
        return emailVerified && hasInstitutionalEmail();
    }

    /** Whether the registered email address has been verified. */
    public boolean isEmailVerified() {
        return emailVerified;
    }

    /**
     * Updates the email verification state.
     *
     * This method must only be called with true by a trusted
     * backend verification process.
     */
    public void setEmailVerified(boolean emailVerified) {
        this.emailVerified = emailVerified;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (!(o instanceof User other)) {
            return false;
        }

        return getId() != null && getId().equals(other.getId());
    }

    @Override
    public int hashCode() {
        return User.class.hashCode();
    }
}
