package tn.bloodlink.donor.access;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRequestRepository extends JpaRepository<AccountRequest, Long> {
    List<AccountRequest> findAllByOrderByCreatedAtDesc();
    boolean existsByKindAndEmailIgnoreCaseAndStatus(Place.Kind kind, String email, AccountRequest.Status status);
    boolean existsByEmailIgnoreCaseAndStatus(String email, AccountRequest.Status status);
    long countByStatus(AccountRequest.Status status);
}
