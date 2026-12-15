package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface BankStockRepository extends JpaRepository<BankStock, Long> {
    List<BankStock> findByPlaceCodeIgnoreCase(String placeCode);
    Optional<BankStock> findByPlaceCodeIgnoreCaseAndBloodType(String placeCode, String bloodType);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BankStock> findLockedByPlaceCodeIgnoreCaseAndBloodType(String placeCode, String bloodType);
}
