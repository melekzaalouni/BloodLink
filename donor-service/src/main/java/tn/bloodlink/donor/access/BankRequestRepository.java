package tn.bloodlink.donor.access;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BankRequestRepository extends JpaRepository<BankRequest, Long> {
    List<BankRequest> findByHospitalCodeIgnoreCaseOrderByCreatedAtDesc(String hospitalCode);
    List<BankRequest> findByBankCodeIgnoreCaseOrderByCreatedAtDesc(String bankCode);
}
