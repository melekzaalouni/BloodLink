package tn.bloodlink.donor.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.bloodlink.donor.domain.Donor;

public interface DonorRepository extends JpaRepository<Donor, Long> {

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByCin(String cin);
    boolean existsByCinAndIdNot(String cin, Long id);
}