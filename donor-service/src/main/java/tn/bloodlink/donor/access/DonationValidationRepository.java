package tn.bloodlink.donor.access;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DonationValidationRepository extends JpaRepository<DonationValidation, Long> {
    Optional<DonationValidation> findByAppointmentId(Long appointmentId);
    List<DonationValidation> findByAppointmentIdIn(Collection<Long> appointmentIds);
}
