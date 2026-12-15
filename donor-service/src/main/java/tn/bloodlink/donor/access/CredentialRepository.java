package tn.bloodlink.donor.access;

import java.util.Optional;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface CredentialRepository extends JpaRepository<Credential, Long> {
    Optional<Credential> findByRoleAndCodeIgnoreCase(String role, String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Credential> findLockedByRoleAndCodeIgnoreCase(String role, String code);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Credential> findLockedByResetDigest(String resetDigest);
}
