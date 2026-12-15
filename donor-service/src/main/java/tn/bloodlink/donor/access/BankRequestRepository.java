package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface BankRequestRepository extends JpaRepository<BankRequest, Long> {
    List<BankRequest> findByHospitalCodeIgnoreCaseOrderByCreatedAtDesc(String hospitalCode);
    List<BankRequest> findByBankCodeIgnoreCaseOrderByCreatedAtDesc(String bankCode);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BankRequest> findLockedById(Long id);
}
