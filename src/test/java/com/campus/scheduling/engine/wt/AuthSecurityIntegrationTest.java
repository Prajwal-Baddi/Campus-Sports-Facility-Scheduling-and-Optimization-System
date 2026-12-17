package com.campus.scheduling.engine.wt;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.support.AbstractIntegrationTest;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AuthSecurityIntegrationTest extends AbstractIntegrationTest {

    private static String uniqueEmail() {
        return "auth-" + UUID.randomUUID() + "@campus.test";
    }

    private static Map<String, Object> registration(String email, String password, String role) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "Reg User");
        body.put("email", email);
        body.put("password", password);
        if (role != null) {
            body.put("role", role);
        }
        return body;
    }

    private static Map<String, Object> facilityBody() {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", "IT-Forbidden-" + UUID.randomUUID());
        body.put("sportType", "BADMINTON");
        body.put("location", "Hall");
        body.put("capacity", 8);
        body.put("openingTime", "06:00");
        body.put("closingTime", "22:00");
        return body;
    }

    // ------------------------------------------------------------------ registration

    @Test
    void campusRegistrationCreatesAStudentAndNeverReturnsCredentials() throws Exception {
        String email = "auth-" + UUID.randomUUID() + "@kletech.ac.in";

        postJson("/api/v1/auth/register", null, registration(email.toUpperCase(java.util.Locale.ROOT), PASSWORD, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.role").value("STUDENT"))
                .andExpect(jsonPath("$.data.email").value(email))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void publicRegistrationCannotGrantAnyPrivilegedRole() throws Exception {
        String email = uniqueEmail();
        postJson("/api/v1/auth/register", null, registration(email, PASSWORD, "FACULTY_STAFF"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        assertThat(userDataService.findByEmail(email)).isEmpty();

        postJson("/api/v1/auth/register", null, registration(email, PASSWORD, "STUDENT"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("OTHERS"));

        postJson("/api/v1/auth/register", null, registration(uniqueEmail(), PASSWORD, "SYSTEM_ADMIN"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        postJson("/api/v1/auth/register", null, registration(uniqueEmail(), PASSWORD, "INSTITUTIONAL_ADMIN"))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"gmail.com", "kleetch.ac.in", "kletech.ac.in.example.org"})
    void nonCampusSignupGetsOnlyOthersBookingPermissions(String domain) throws Exception {
        String email = "auth-" + UUID.randomUUID() + "@" + domain;
        postJson("/api/v1/auth/register", null, registration(email, PASSWORD, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.role").value("OTHERS"));

        var login = postJson("/api/v1/auth/login", null, Map.of("email", email, "password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.role").value("OTHERS"));
        String token = read(login).at("/data/token").asText();
        getJson("/api/v1/auth/me", null).andExpect(status().isUnauthorized());
        getJson("/api/v1/auth/me", token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.role").value("OTHERS"));
        var court = newFacility(SportType.BADMINTON, 10);
        postJson("/api/v1/bookings", token, bookingBody(court, day(3), "10:00", "11:00", 4,
                BookingCategory.STUDENT)).andExpect(status().isForbidden());
        postJson("/api/v1/bookings", token, bookingBody(court, day(3), "10:00", "11:00", 4,
                BookingCategory.OTHERS)).andExpect(status().isCreated());
    }

    @Test
    void facultyAccessRequiresASystemAdministratorAndIsAudited() throws Exception {
        String endpoint = "/api/v1/admin/faculty-access";
        User student = newUser(Role.STUDENT);
        User systemAdmin = newUser(Role.SYSTEM_ADMIN);
        String systemToken = tokenFor(systemAdmin);
        String institutionToken = tokenFor(newUser(Role.INSTITUTIONAL_ADMIN));
        Map<String, Object> approval = Map.of(
                "email", student.getEmail(), "approved", true, "reason", "Confirmed on staff roster");
        patchJson(endpoint, tokenFor(student), approval).andExpect(status().isForbidden());
        patchJson(endpoint, institutionToken, approval).andExpect(status().isForbidden());
        getJson(endpoint, institutionToken).andExpect(status().isForbidden());
        getJson(endpoint, tokenFor(student)).andExpect(status().isForbidden());
        getJson(endpoint + "?search=" + student.getEmail().toUpperCase(), systemToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].assignedRole").value("STUDENT"))
                .andExpect(jsonPath("$.data.content[0].active").value(true))
                .andExpect(jsonPath("$.data.content[0].passwordHash").doesNotExist());
        getJson(endpoint + "?search=" + systemAdmin.getEmail(), systemToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].assignedRole").value("SYSTEM_ADMIN"));
        patchJson(endpoint, systemToken, Map.of("email", systemAdmin.getEmail(),
                "approved", false, "reason", "Test admin protection")).andExpect(status().isForbidden());
        patchJson(endpoint, systemToken, Map.of("email", student.getEmail(), "approved", true))
                .andExpect(status().isBadRequest());

        patchJson(endpoint, systemToken, approval).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approved").value(true));
        patchJson(endpoint, systemToken, approval).andExpect(status().isOk());
        assertThat(userDataService.getById(student.getId()).getRole()).isEqualTo(Role.FACULTY_STAFF);
        String audit = "/api/v1/admin/audit-logs?action=FACULTY_ACCESS_CHANGED&entityId=" + student.getId();
        getJson(audit, systemToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].actorId").value(systemAdmin.getId()))
                .andExpect(jsonPath("$.data.content[0].reason").value("Confirmed on staff roster"));

        patchJson(endpoint, systemToken, Map.of("email", student.getEmail(),
                "approved", false, "reason", "Staff access ended"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.assignedRole").value("OTHERS"));
        assertThat(userDataService.getById(student.getId()).getRole()).isEqualTo(Role.OTHERS);
        getJson(audit, systemToken).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(2));
    }

    @Test
    void pendingFacultyUsesEmailBasedPermissionsUntilApproved() throws Exception {
        User faculty = newUser(Role.FACULTY_STAFF);
        jdbcTemplate.update("UPDATE users SET faculty_approved = false WHERE id = ?", faculty.getId());
        assertThat(userDataService.getById(faculty.getId()).getRole()).isEqualTo(Role.OTHERS);

        var court = newFacility(SportType.BADMINTON, 10);
        var body = bookingBody(court, day(3), "10:00", "11:00", 4,
                BookingCategory.FACULTY_STAFF);
        String facultyToken = tokenFor(faculty);
        postJson("/api/v1/bookings", facultyToken, body).andExpect(status().isForbidden());

        String admin = tokenFor(newUser(Role.SYSTEM_ADMIN));
        getJson("/api/v1/admin/faculty-access?search=" + faculty.getEmail(), admin)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content[0].assignedRole").value("FACULTY_STAFF"))
                .andExpect(jsonPath("$.data.content[0].effectiveRole").value("OTHERS"))
                .andExpect(jsonPath("$.data.content[0].approved").value(false));
        patchJson("/api/v1/admin/faculty-access", admin, Map.of("email", faculty.getEmail(),
                "approved", true, "reason", "Confirmed on staff roster")).andExpect(status().isOk());

        postJson("/api/v1/bookings", facultyToken, body).andExpect(status().isCreated());
    }

    @Test
    void aDuplicateEmailIsRejected() throws Exception {
        String email = uniqueEmail();
        postJson("/api/v1/auth/register", null, registration(email, PASSWORD, null)).andExpect(status().isCreated());

        postJson("/api/v1/auth/register", null, registration(email.toUpperCase(), PASSWORD, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error.code").value("DUPLICATE_RESOURCE"));
    }

    @Test
    void weakPasswordsAndBadEmailsAreRejectedWithFieldViolations() throws Exception {
        postJson("/api/v1/auth/register", null, registration(uniqueEmail(), "short", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error.violations[?(@.field=='password')]").isNotEmpty());

        postJson("/api/v1/auth/register", null, registration("not-an-email", PASSWORD, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.violations[?(@.field=='email')]").isNotEmpty());
    }

    // ------------------------------------------------------------------ login

    @Test
    void loginReturnsATokenThatWorks() throws Exception {
        User user = newUser(Role.STUDENT);

        String token = read(postJson("/api/v1/auth/login", null,
                Map.of("email", user.getEmail(), "password", PASSWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.data.user.email").value(user.getEmail()))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist()))
                .at("/data/token").asText();
        assertThat(token).isNotBlank();

        getJson("/api/v1/facilities", token).andExpect(status().isOk());
    }

    @Test
    void everyLoginFailureLooksTheSame() throws Exception {
        User user = newUser(Role.STUDENT);
        User disabled = newUser(Role.STUDENT);
        jdbcTemplate.update("update users set active = false where id = ?", disabled.getId());

        List<Map<String, Object>> attempts = List.of(
                Map.of("email", user.getEmail(), "password", "Wrong-Passw0rd-1"),
                Map.of("email", "nobody-" + UUID.randomUUID() + "@campus.test", "password", PASSWORD),
                Map.of("email", disabled.getEmail(), "password", PASSWORD));

        String firstMessage = null;
        for (Map<String, Object> attempt : attempts) {
            var body = read(postJson("/api/v1/auth/login", null, attempt)
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.error.code").value("INVALID_CREDENTIALS")));
            String message = body.at("/error/message").asText();
            if (firstMessage == null) {
                firstMessage = message;
            }
            assertThat(message).isEqualTo(firstMessage);
        }
    }

    // ------------------------------------------------------------------ tokens

    @Test
    void protectedEndpointsRequireAValidToken() throws Exception {
        getJson("/api/v1/facilities", null)
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error.code").value("AUTHENTICATION_REQUIRED"));

        getJson("/api/v1/facilities", "not.a.jwt").andExpect(status().isUnauthorized());
    }

    @Test
    void aTokenStopsWorkingWhenTheAccountIsDeactivated() throws Exception {
        User user = newUser(Role.STUDENT);
        String token = tokenFor(user);
        getJson("/api/v1/facilities", token).andExpect(status().isOk());

        jdbcTemplate.update("update users set active = false where id = ?", user.getId());

        getJson("/api/v1/facilities", token).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ authorization matrix

    @Test
    void studentsCannotUseAdministrativeEndpoints() throws Exception {
        String token = tokenFor(newUser(Role.STUDENT));

        getJson("/api/v1/bookings", token).andExpect(status().isForbidden());
        getJson("/api/v1/admin/audit-logs", token).andExpect(status().isForbidden());
        getJson("/api/v1/admin/performance", token).andExpect(status().isForbidden());
        postJson("/api/v1/admin/facilities", token, facilityBody()).andExpect(status().isForbidden());
        postJson("/api/v1/scheduling/optimize", token, Map.of("requests", List.of()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("ACCESS_DENIED"));
        getJson("/actuator/metrics", token).andExpect(status().isForbidden());
    }

    @Test
    void institutionalAdminsManageBookingsButCannotReadAuditOrPerformance() throws Exception {
        String token = tokenFor(newUser(Role.INSTITUTIONAL_ADMIN));

        getJson("/api/v1/bookings", token).andExpect(status().isOk());
        getJson("/api/v1/admin/audit-logs", token).andExpect(status().isForbidden());
        getJson("/api/v1/admin/performance", token).andExpect(status().isForbidden());
    }

    @Test
    void systemAdminsCanReadAuditAndPerformance() throws Exception {
        String token = tokenFor(newUser(Role.SYSTEM_ADMIN));

        getJson("/api/v1/admin/audit-logs", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isArray());
        getJson("/api/v1/admin/performance", token).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.metricsScope").isNotEmpty());
    }

    @Test
    void actuatorMetricsRequireALogin() throws Exception {
        getJson("/actuator/metrics", null).andExpect(status().isUnauthorized());
    }

    @Test
    void unknownPathsReturnTheStandardNotFoundEnvelope() throws Exception {
        String token = tokenFor(newUser(Role.STUDENT));

        getJson("/api/v1/does-not-exist", token)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error.code").value("RESOURCE_NOT_FOUND"));
    }
}