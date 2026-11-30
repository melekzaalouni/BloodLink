package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffMemberRepository extends JpaRepository<StaffMember, Long> {
    Optional<StaffMember> findByRoleAndCodeIgnoreCase(String role, String code);
    List<StaffMember> findByRoleAndPlaceCodeIgnoreCaseOrderByFullName(String role, String placeCode);
    boolean existsByCodeIgnoreCase(String code);
}
