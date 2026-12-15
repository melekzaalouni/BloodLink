package tn.bloodlink.donor.integration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tn.bloodlink.donor.access.BankRequest;
import tn.bloodlink.donor.access.BankStock;

@Component
public class ProjectionRecorder {
    private final ProjectionEvents events;
    private final boolean enabled;

    public ProjectionRecorder(ProjectionEvents events, @Value("${bloodlink.projection.enabled:false}") boolean enabled) {
        this.events = events; this.enabled = enabled;
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public void stock(BankStock row) {
        if (enabled) events.save(ProjectionEvent.stock(row.getPlaceCode(), row.getBloodType(), row.getUnits(), row.getThreshold()));
    }
    @Transactional(propagation = Propagation.MANDATORY)
    public void request(BankRequest row) {
        if (enabled) events.save(ProjectionEvent.request(row.getId(), row.getBankCode(), row.getHospitalCode(), row.getBloodType(), row.getUnits(), row.getStatus().name()));
    }
}
