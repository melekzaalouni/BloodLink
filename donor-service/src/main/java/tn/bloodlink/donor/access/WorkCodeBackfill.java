package tn.bloodlink.donor.access;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Gives a work code to institutions created before work codes existed. Runs at startup, changes nothing else. */
@Component
@Order(100)
public class WorkCodeBackfill implements CommandLineRunner {
    private final PlaceRepository places;
    private final WorkCodePolicy policy;

    public WorkCodeBackfill(PlaceRepository places, WorkCodePolicy policy) { this.places = places; this.policy = policy; }

    @Override
    public void run(String... args) {
        for (Place p : places.findAll()) {
            if (p.getWorkCode() == null || p.getWorkCode().isBlank()) { p.assignWorkCode(policy.newInstitutionCode()); places.save(p); }
        }
    }
}
