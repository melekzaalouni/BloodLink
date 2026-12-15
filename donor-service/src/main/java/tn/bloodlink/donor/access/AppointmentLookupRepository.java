package tn.bloodlink.donor.access;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;

/** Second repository on the existing Appointment entity, so AppointmentRepository stays untouched. */
public interface AppointmentLookupRepository extends JpaRepository<Appointment, Long> {
    @Query("""
            select a from Appointment a
            where lower(trim(a.bankName)) = lower(trim(:bankName))
              and a.status = :status and a.scheduledAt between :from and :to
            """)
    List<Appointment> findByBankNameAndStatusAndScheduledAtBetween(@Param("bankName") String bankName,
            @Param("status") AppointmentStatus status, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
