package tn.bloodlink.donor.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import tn.bloodlink.donor.domain.BloodRequest;

public interface BloodRequestRepository extends JpaRepository<BloodRequest, Long> {
    /** The appeal published to the donors for one bank request (v6), linked by BankRequest id. */
    List<BloodRequest> findByExternalRef(Long externalRef);
}
