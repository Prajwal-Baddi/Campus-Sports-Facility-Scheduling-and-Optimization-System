package com.campus.scheduling.dataset;

import java.time.LocalDate;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.junit.jupiter.api.Test;

import com.campus.scheduling.common.enums.BookingCategory;
import com.campus.scheduling.common.enums.BookingStatus;
import com.campus.scheduling.common.enums.SportType;

class DatasetRowParserTest {

    private static final String HEADER = "booking_id,booking_date,day_of_week,month,hour,sport,duration_hours,"
            + "players,booking_type,payment_method,booking_status,weather,hourly_rate,total_amount,"
            + "customer_rating,resource_id,resource_name,start_time,end_time,";

    private static final String COMPLETED = "1,24-11-2025,Monday,November,11,Cricket,2,13,Others,Cash,"
            + "Completed,Sunny,1500,3000,4.5,CRI-03,Cricket Ground 3,11:00,13:00,";
    private static final String CANCELLED = "5,10-02-2025,Monday,February,16,Cricket,3,15,Students,UPI,"
            + "Cancelled,Cloudy,1500,0,,CRI-03,Cricket Ground 3,16:00,19:00,";
    private static final String NO_SHOW = "20,05-03-2025,Wednesday,March,9,Badminton,1,6,Faculty/Staff,Cash,"
            + "No-show,Rainy,600,600,,BAD-01,Badminton Court 1,09:00,10:00,";
    private static final String MARKED = "1301,15-10-2025,Wednesday,October,10,Badminton,2,10,Students,Cash,"
            + "Completed,Sunny,600,1200,4.5,BAD-01,Badminton Court 1,10:00,12:00,overlap_A_10_12";
    private static final String MIDNIGHT = "31,01-06-2025,Sunday,June,22,Football,2,10,Others,Card,"
            + "Completed,Sunny,1200,2400,4.0,FOO-01,Football Field 1,22:00,24:00:00,";

    private static String csv(String... lines) {
        return String.join("\r\n", lines) + "\r\n";
    }

    @Test
    void mapsTheRealLayout() {
        DatasetRowParser.Result result = DatasetRowParser.parse(csv(HEADER, COMPLETED, CANCELLED, NO_SHOW, MARKED));

        assertThat(result.totalRecords()).isEqualTo(4);
        assertThat(result.problems()).isEmpty();
        assertThat(result.rows()).hasSize(4);

        DatasetRow completed = result.rows().get(0);
        assertThat(completed.bookingId()).isEqualTo(1L);
        assertThat(completed.date()).isEqualTo(LocalDate.of(2025, 11, 24));
        assertThat(completed.startTime()).isEqualTo(LocalTime.of(11, 0));
        assertThat(completed.endTime()).isEqualTo(LocalTime.of(13, 0));
        assertThat(completed.sport()).isEqualTo(SportType.CRICKET);
        assertThat(completed.category()).isEqualTo(BookingCategory.OTHERS);
        assertThat(completed.status()).isEqualTo(BookingStatus.COMPLETED);
        assertThat(completed.players()).isEqualTo(13);
        assertThat(completed.resourceName()).isEqualTo("Cricket Ground 3");
        assertThat(completed.resourceCode()).isEqualTo("CRI-03");
        assertThat(completed.marker()).isNull();
        assertThat(completed.purpose()).isEqualTo("Dataset booking #1");

        DatasetRow cancelled = result.rows().get(1);
        assertThat(cancelled.status()).isEqualTo(BookingStatus.CANCELLED);
        assertThat(cancelled.category()).isEqualTo(BookingCategory.STUDENT);

        DatasetRow noShow = result.rows().get(2);
        assertThat(noShow.status()).isEqualTo(BookingStatus.NO_SHOW);
        assertThat(noShow.category()).isEqualTo(BookingCategory.FACULTY_STAFF);
        assertThat(noShow.sport()).isEqualTo(SportType.BADMINTON);

        DatasetRow marked = result.rows().get(3);
        assertThat(marked.marker()).isEqualTo("overlap_A_10_12");
        assertThat(marked.purpose()).isEqualTo("Dataset booking #1301 (overlap_A_10_12)");
    }

    @Test
    void mapsInstitutionalEvents() {
        String events = COMPLETED.replace(",Others,", ",Institutional Events,");

        assertThat(DatasetRowParser.parse(csv(HEADER, events)).rows().get(0).category())
                .isEqualTo(BookingCategory.INSTITUTIONAL_EVENT);
    }

    @Test
    void recordsEndingAtOrAfterMidnightAreRejectedWithAReason() {
        DatasetRowParser.Result result = DatasetRowParser.parse(csv(HEADER, COMPLETED, MIDNIGHT));

        assertThat(result.rows()).hasSize(1);
        assertThat(result.problems()).hasSize(1);
        DatasetRowParser.Problem problem = result.problems().get(0);
        assertThat(problem.bookingId()).isEqualTo(31L);
        assertThat(problem.recordNumber()).isEqualTo(3L);
        assertThat(problem.reason()).contains("midnight");

        String afterMidnight = MIDNIGHT.replace("24:00:00", "25:00:00");
        assertThat(DatasetRowParser.parse(csv(HEADER, afterMidnight)).problems().get(0).reason())
                .contains("midnight");
    }

    @Test
    void rejectsAnUnsupportedSport() {
        DatasetRowParser.Result result =
                DatasetRowParser.parse(csv(HEADER, COMPLETED.replace(",Cricket,2,", ",Squash,2,")));

        assertThat(result.rows()).isEmpty();
        assertThat(result.problems().get(0).reason()).contains("sport 'Squash'");
    }

    @Test
    void rejectsAnImpossibleDate() {
        DatasetRowParser.Result result =
                DatasetRowParser.parse(csv(HEADER, COMPLETED.replace("24-11-2025", "31-02-2025")));

        assertThat(result.problems().get(0).reason()).contains("booking_date");
    }

    @Test
    void rejectsADurationThatContradictsTheTimes() {
        DatasetRowParser.Result result =
                DatasetRowParser.parse(csv(HEADER, COMPLETED.replace(",Cricket,2,13,", ",Cricket,3,13,")));

        assertThat(result.problems().get(0).reason()).contains("duration_hours");
    }

    @Test
    void rejectsANonPositivePlayerCount() {
        DatasetRowParser.Result result =
                DatasetRowParser.parse(csv(HEADER, COMPLETED.replace(",2,13,Others", ",2,0,Others")));

        assertThat(result.problems().get(0).reason()).contains("players");
    }

    @Test
    void rejectsADuplicateBookingId() {
        DatasetRowParser.Result result = DatasetRowParser.parse(csv(HEADER, COMPLETED, COMPLETED));

        assertThat(result.rows()).hasSize(1);
        assertThat(result.problems()).hasSize(1);
        assertThat(result.problems().get(0).reason()).contains("duplicate");
    }

    @Test
    void worksWithoutTheTrailingMarkerColumn() {
        String header = HEADER.substring(0, HEADER.length() - 1);
        String row = COMPLETED.substring(0, COMPLETED.length() - 1);

        DatasetRowParser.Result result = DatasetRowParser.parse(csv(header, row));

        assertThat(result.rows()).hasSize(1);
        assertThat(result.rows().get(0).marker()).isNull();
    }

    @Test
    void aMissingRequiredColumnIsFatal() {
        assertThatThrownBy(() -> DatasetRowParser.parse(csv(HEADER.replace("players,", ""), COMPLETED)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("players");
    }

    @Test
    void anEmptyFileIsFatal() {
        assertThatThrownBy(() -> DatasetRowParser.parse(""))
                .isInstanceOf(IllegalArgumentException.class);
    }
}