package tn.bloodlink.donor.access;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import tn.bloodlink.donor.domain.Donor;

/** Second repository on the existing Donor entity, so DonorRepository stays untouched. */
public interface DonorLookupRepository extends JpaRepository<Donor, Long> {
    Optional<Donor> findByEmailIgnoreCase(String email);
    boolean existsByCin(String cin);
    java.util.List<Donor> findByCin(String cin);
}
