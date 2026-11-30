package tn.bloodlink.donor.access;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DonorProfileRepository extends JpaRepository<DonorProfile, Long> {
    Optional<DonorProfile> findByCodeIgnoreCase(String code);
    Optional<DonorProfile> findByDonorId(Long donorId);
}
