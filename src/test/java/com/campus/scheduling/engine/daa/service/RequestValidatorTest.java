package com.campus.scheduling.engine.daa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.common.exception.BusinessRuleViolationException;
import com.campus.scheduling.common.exception.InvalidRequestException;
import com.campus.scheduling.common.response.ApiError.FieldViolation;
import com.campus.scheduling.engine.daa.model.RequestAnalysis;
import com.campus.scheduling.engine.daa.model.SchedulingRequest;
import static com.campus.scheduling.support.TestData.TODAY;
import static com.campus.scheduling.support.TestData.TOMORROW;
import static com.campus.scheduling.support.TestData.clock;
import static com.campus.scheduling.support.TestData.iv;
import static com.campus.scheduling.support.TestData.properties;
import static com.campus.scheduling.support.TestData.request;
import static com.campus.scheduling.support.TestData.t;

class RequestValidatorTest {

    private final RequestValidator validator = new RequestValidator(properties(), clock());

    private static SchedulingRequest studentRequest(java.time.LocalDate date, String start, String end) {
        return request(Role.STUDENT, BookingCategory.STUDENT, date, start, end, 4);
    }

    @Test
    void acceptsAValidRequest() {
        RequestAnalysis analysis = validator.analyze(studentRequest(TOMORROW, "10:00", "11:00"));

        assertThat(analysis.isValid()).isTrue();
        assertThat(analysis.isWellFormed()).isTrue();
        assertThat(analysis.interval()).isEqualTo(iv("10:00", "11:00"));
        assertThat(analysis.durationMinutes()).isEqualTo(60);
        assertThat(validator.requireValid(studentRequest(TOMORROW, "10:00", "11:00")).interval())
                .isEqualTo(iv("10:00", "11:00"));
    }

    @Test
    void reportsEveryMissingField() {
        SchedulingRequest empty = new SchedulingRequest(null, null, null, null, null, null, null, null,
                null, false, null, null);

        RequestAnalysis analysis = validator.analyze(empty);

        assertThat(analysis.isWellFormed()).isFalse();
        assertThat(analysis.interval()).isNull();
        assertThat(analysis.invalidFields()).extracting(FieldViolation::field).containsExactlyInAnyOrder(
                "requesterId", "requesterRole", "facilityId", "date", "startTime", "endTime",
                "category", "participantCount");
    }

    @Test
    void aNullRequestIsInvalid() {
        RequestAnalysis analysis = validator.analyze(null);

        assertThat(analysis.invalidFields()).extracting(FieldViolation::field).containsExactly("request");
    }

    @Test
    void missingFieldsProduceABadRequestWithViolations() {
        SchedulingRequest noFacility = new SchedulingRequest(1L, Role.STUDENT, null, TOMORROW, t("10:00"),
                t("11:00"), 4, BookingCategory.STUDENT, null, false, null, null);

        assertThatThrownBy(() -> validator.requireValid(noFacility))
                .isInstanceOfSatisfying(InvalidRequestException.class, ex ->
                        assertThat(ex.getViolations()).extracting(FieldViolation::field).contains("facilityId"));
    }

    @Test
    void endNotAfterStartIsAnInvalidField() {
        RequestAnalysis analysis = validator.analyze(studentRequest(TOMORROW, "11:00", "10:00"));

        assertThat(analysis.interval()).isNull();
        assertThat(analysis.invalidFields()).extracting(FieldViolation::field).contains("endTime");
    }

    @Test
    void participantCountMustBePositive() {
        SchedulingRequest zero = request(Role.STUDENT, BookingCategory.STUDENT, TOMORROW, "10:00", "11:00", 0);

        assertThat(validator.analyze(zero).invalidFields()).extracting(FieldViolation::field)
                .contains("participantCount");
    }

    @Test
    void purposeLengthIsLimited() {
        SchedulingRequest longPurpose = new SchedulingRequest(1L, Role.STUDENT, 1L, TOMORROW, t("10:00"),
                t("11:00"), 4, BookingCategory.STUDENT, "x".repeat(256), false, null, null);

        assertThat(validator.analyze(longPurpose).invalidFields()).extracting(FieldViolation::field)
                .contains("purpose");
    }

    @Test
    void timesMustFallOnTheSlotGrid() {
        SchedulingRequest misaligned = studentRequest(TOMORROW, "10:10", "11:00");

        RequestAnalysis analysis = validator.analyze(misaligned);

        assertThat(analysis.isWellFormed()).isTrue();
        assertThat(analysis.ruleViolations()).anyMatch(message -> message.contains("30-minute"));
        assertThatThrownBy(() -> validator.requireValid(misaligned))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("30-minute");
    }

    @Test
    void secondsMakeATimeMisaligned() {
        SchedulingRequest withSeconds = new SchedulingRequest(1L, Role.STUDENT, 1L, TOMORROW,
                java.time.LocalTime.of(10, 0, 30), t("11:00"), 4, BookingCategory.STUDENT,
                null, false, null, null);

        assertThat(validator.analyze(withSeconds).ruleViolations()).anyMatch(m -> m.contains("30-minute"));
    }

    @Test
    void rejectsBookingsLongerThanTheMaximum() {
        assertThat(validator.analyze(studentRequest(TOMORROW, "10:00", "14:00")).ruleViolations())
                .anyMatch(message -> message.contains("at most 180 minutes"));
        assertThat(validator.analyze(studentRequest(TOMORROW, "10:00", "13:00")).isValid()).isTrue();
    }

    @Test
    void rejectsBookingsShorterThanTheMinimum() {
        RequestValidator strict = new RequestValidator(properties(30, 60, 180, 30), clock());

        assertThat(strict.analyze(studentRequest(TOMORROW, "10:00", "10:30")).ruleViolations())
                .anyMatch(message -> message.contains("at least 60 minutes"));
        assertThat(strict.analyze(studentRequest(TOMORROW, "10:00", "11:00")).isValid()).isTrue();
    }

    @Test
    void rejectsAStartThatHasAlreadyPassed() {
        // The fixed clock is 09:00 today.
        assertThat(validator.analyze(studentRequest(TODAY, "08:00", "09:00")).ruleViolations())
                .anyMatch(message -> message.contains("already passed"));
    }

    @Test
    void aStartExactlyNowOrLaterTodayIsAccepted() {
        assertThat(validator.analyze(studentRequest(TODAY, "09:00", "10:00")).isValid()).isTrue();
        assertThat(validator.analyze(studentRequest(TODAY, "09:30", "10:30")).isValid()).isTrue();
    }

    @Test
    void rejectsDatesBeyondTheAdvanceBookingWindow() {
        assertThat(validator.analyze(studentRequest(TODAY.plusDays(30), "10:00", "11:00")).isValid()).isTrue();
        assertThat(validator.analyze(studentRequest(TODAY.plusDays(31), "10:00", "11:00")).ruleViolations())
                .anyMatch(message -> message.contains("30 days in advance"));
    }

    @Test
    void ruleViolationsAreCombinedInTheExceptionMessage() {
        SchedulingRequest bad = studentRequest(TODAY.plusDays(31), "10:10", "14:00");

        assertThatThrownBy(() -> validator.requireValid(bad))
                .isInstanceOf(BusinessRuleViolationException.class)
                .hasMessageContaining("30-minute")
                .hasMessageContaining("at most 180 minutes")
                .hasMessageContaining("30 days in advance");
    }
}