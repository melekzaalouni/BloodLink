package tn.bloodlink.donor.access;

import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Gives an 8-character work code to institutions that have none or an older longer one. Runs at startup, changes nothing else. */
@Component
@Order(100)
public class WorkCodeBackfill implements CommandLineRunner {
    private final PlaceRepository places;
    private final WorkCodePolicy policy;

    public WorkCodeBackfill(PlaceRepository places, WorkCodePolicy policy) { this.places = places; this.policy = policy; }

    @Override
    public void run(String... args) {
        for (Place p : places.findAll()) {
            if (p.getWorkCode() == null || p.getWorkCode().strip().length() != SharedWorkCodePolicy.LENGTH) { p.assignWorkCode(policy.newInstitutionCode()); places.save(p); }
        }
    }
}
