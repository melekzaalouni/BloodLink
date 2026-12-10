package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BankStockRepository extends JpaRepository<BankStock, Long> {
    List<BankStock> findByPlaceCodeIgnoreCase(String placeCode);
    Optional<BankStock> findByPlaceCodeIgnoreCaseAndBloodType(String placeCode, String bloodType);
}
