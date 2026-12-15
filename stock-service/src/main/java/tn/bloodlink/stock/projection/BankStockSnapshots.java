package tn.bloodlink.stock.projection;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface BankStockSnapshots extends JpaRepository<BankStockSnapshot, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BankStockSnapshot> findLockedById(String id);
}
