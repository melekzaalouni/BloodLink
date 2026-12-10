package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;

/** Second repository on the existing Appointment entity, so AppointmentRepository stays untouched. */
public interface AppointmentLookupRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByBankNameAndStatusAndScheduledAtBetween(String bankName, AppointmentStatus status, LocalDateTime from, LocalDateTime to);
}
