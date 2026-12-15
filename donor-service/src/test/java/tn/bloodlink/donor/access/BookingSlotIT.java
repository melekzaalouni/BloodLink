package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;
import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;
import tn.bloodlink.donor.repository.AppointmentRepository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
class BookingSlotIT {
    @Autowired AppointmentRepository appointments;

    @Test void databaseAllowsOneActiveBookingPerBankAndTimeAndKeepsCancelledHistory() {
        var time = LocalDateTime.of(2099, 4, 16, 9, 0);
        var active = appointments.saveAndFlush(new Appointment(1L, "Fixture Bank", time));
        assertThatThrownBy(() -> appointments.saveAndFlush(new Appointment(2L, " fixture bank ", time)))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(appointments.saveAndFlush(new Appointment(2L, "Other Bank", time)).getId()).isNotNull();
        var later = appointments.saveAndFlush(new Appointment(2L, "Fixture Bank", time.plusHours(1)));
        later.setScheduledAt(time);
        assertThatThrownBy(() -> appointments.saveAndFlush(later)).isInstanceOf(DataIntegrityViolationException.class);
        active.setStatus(AppointmentStatus.CANCELLED);
        appointments.saveAndFlush(active);
        assertThat(appointments.saveAndFlush(new Appointment(2L, "Fixture Bank", time)).getId()).isNotNull();
        assertThat(appointments.findById(active.getId()).orElseThrow().getStatus()).isEqualTo(AppointmentStatus.CANCELLED);
    }
}
