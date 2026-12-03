package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.bloodlink.donor.domain.Appointment;

/** Another repository on the existing Appointment entity (AppointmentRepository and AppointmentLookupRepository stay untouched). */
public interface BankAppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByDonorIdOrderByScheduledAtDesc(Long donorId);
    long countByBankNameIgnoreCase(String bankName);
    List<Appointment> findByBankNameIgnoreCaseAndScheduledAtBetweenOrderByScheduledAt(String bankName, LocalDateTime from, LocalDateTime to);
}
