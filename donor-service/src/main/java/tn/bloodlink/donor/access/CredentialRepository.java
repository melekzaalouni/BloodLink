package tn.bloodlink.donor.access;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CredentialRepository extends JpaRepository<Credential, Long> {
    Optional<Credential> findByRoleAndCodeIgnoreCase(String role, String code);
}
