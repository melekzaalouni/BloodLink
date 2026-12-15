package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import tn.bloodlink.donor.domain.Appointment;

/** Another repository on the existing Appointment entity (AppointmentRepository and AppointmentLookupRepository stay untouched). */
public interface BankAppointmentRepository extends JpaRepository<Appointment, Long> {
    List<Appointment> findByDonorIdOrderByScheduledAtDesc(Long donorId);
    long countByBankNameIgnoreCase(String bankName);
    List<Appointment> findByBankNameIgnoreCaseAndScheduledAtBetweenOrderByScheduledAt(String bankName, LocalDateTime from, LocalDateTime to);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Appointment> findLockedById(Long id);
}
