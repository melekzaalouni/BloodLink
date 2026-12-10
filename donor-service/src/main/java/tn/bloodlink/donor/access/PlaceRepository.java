package tn.bloodlink.donor.access;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PlaceRepository extends JpaRepository<Place, Long> {
    Optional<Place> findByKindAndCodeIgnoreCase(Place.Kind kind, String code);
    List<Place> findByKindOrderByName(Place.Kind kind);
    Optional<Place> findByKindAndNameIgnoreCase(Place.Kind kind, String name);
    List<Place> findByKindAndContactEmailIgnoreCase(Place.Kind kind, String email);
    boolean existsByContactEmailIgnoreCase(String email);
}
