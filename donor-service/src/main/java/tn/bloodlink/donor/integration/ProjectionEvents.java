package tn.bloodlink.donor.integration;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProjectionEvents extends JpaRepository<ProjectionEvent, Long> {
    List<ProjectionEvent> findTop8ByNextAttemptLessThanEqualOrderById(Instant eligible);
}
