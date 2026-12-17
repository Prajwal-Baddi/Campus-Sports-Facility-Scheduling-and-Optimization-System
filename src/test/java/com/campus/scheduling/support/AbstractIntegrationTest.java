
package com.campus.scheduling.support;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.enums.SportType;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import com.campus.scheduling.engine.dbms.entity.Facility;
import com.campus.scheduling.engine.dbms.entity.User;
import com.campus.scheduling.engine.dbms.service.BookingDataService;
import com.campus.scheduling.engine.dbms.service.FacilityDataService;
import com.campus.scheduling.engine.dbms.service.UserDataService;
import com.campus.scheduling.engine.wt.security.JwtService;
import com.campus.scheduling.engine.wt.service.VerificationEmailSender;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Base class of the integration tests: local PostgreSQL database,
 * the full Spring context, and MockMvc.
 *
 * The database is shared and not reset between tests, so every test
 * creates its own uniquely named users and facilities.
 *
 * Database configuration is loaded from application-test.yml.
 * No Docker or Testcontainers is required.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Tag("integration")
public abstract class AbstractIntegrationTest {

    @MockitoBean
    protected VerificationEmailSender verificationEmailSender;

    protected static final String PASSWORD = "Passw0rd-Strong1";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected UserDataService userDataService;

    @Autowired
    protected FacilityDataService facilityDataService;

    @Autowired
    protected BookingDataService bookingDataService;

    @Autowired
    protected PasswordEncoder passwordEncoder;

    @Autowired
    protected JwtService jwtService;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    protected User newUser(Role role) {
        return userDataService.create(
                "IT User",
                "it-" + UUID.randomUUID() + "@campus.test",
                passwordEncoder.encode(PASSWORD),
                role
        );
    }

    protected Facility newFacility(SportType sport, int capacity) {
        return newFacility(sport, capacity, "IT Hall");
    }

    /**
     * Facility open 06:00 to 22:00 with a unique name.
     */
    protected Facility newFacility(
            SportType sport,
            int capacity,
            String location
    ) {
        return facilityDataService.create(
                "IT " + sport + " " + UUID.randomUUID(),
                sport,
                location,
                capacity,
                LocalTime.of(6, 0),
                LocalTime.of(22, 0),
                null
        );
    }

    protected String tokenFor(User user) {
        return jwtService.issue(user.getId()).token();
    }

    protected static LocalDate day(int daysAhead) {
        return LocalDate.now().plusDays(daysAhead);
    }

    protected SchedulingRequest requestFor(
            User user,
            Facility facility,
            LocalDate date,
            String start,
            String end,
            int participants,
            BookingCategory category
    ) {
        return new SchedulingRequest(
                user.getId(),
                user.getRole(),
                facility.getId(),
                date,
                LocalTime.parse(start),
                LocalTime.parse(end),
                participants,
                category,
                null,
                false,
                null,
                null
        );
    }

    protected Map<String, Object> bookingBody(
            Facility facility,
            LocalDate date,
            String start,
            String end,
            int participants,
            BookingCategory category
    ) {
        Map<String, Object> body = new LinkedHashMap<>();

        body.put("facilityId", facility.getId());
        body.put("date", date.toString());
        body.put("startTime", start);
        body.put("endTime", end);
        body.put("participantCount", participants);
        body.put("category", category.name());

        return body;
    }

    // ------------------------------------------------------------------
    // HTTP helpers
    // ------------------------------------------------------------------

    protected ResultActions getJson(String url, String token)
            throws Exception {
        return perform(MockMvcRequestBuilders.get(url), token);
    }

    protected ResultActions postJson(
            String url,
            String token,
            Object body
    ) throws Exception {
        return perform(
                MockMvcRequestBuilders.post(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)),
                token
        );
    }

    protected ResultActions patchJson(
            String url,
            String token,
            Object body
    ) throws Exception {
        return perform(
                MockMvcRequestBuilders.patch(url)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)),
                token
        );
    }

    protected ResultActions patchWithoutBody(String url, String token)
            throws Exception {
        return perform(MockMvcRequestBuilders.patch(url), token);
    }

    private ResultActions perform(
            MockHttpServletRequestBuilder request,
            String token
    ) throws Exception {

        if (token != null) {
            request.header(
                    HttpHeaders.AUTHORIZATION,
                    "Bearer " + token
            );
        }

        return mockMvc.perform(
                request.accept(MediaType.APPLICATION_JSON)
        );
    }

    protected String json(Object value)
            throws JsonProcessingException {
        return objectMapper.writeValueAsString(value);
    }

    protected JsonNode read(ResultActions result)
            throws Exception {
        return objectMapper.readTree(
                result.andReturn()
                        .getResponse()
                        .getContentAsString()
        );
    }

    /**
     * Creates a booking through the API, expects HTTP 201,
     * and returns the newly created booking ID.
     */
    protected long book(
            String token,
            Facility facility,
            LocalDate date,
            String start,
            String end,
            int participants,
            BookingCategory category
    ) throws Exception {

        ResultActions result = postJson(
                "/api/v1/bookings",
                token,
                bookingBody(
                        facility,
                        date,
                        start,
                        end,
                        participants,
                        category
                )
        ).andExpect(status().isCreated());

        return read(result)
                .at("/data/booking/id")
                .asLong();
    }
}
