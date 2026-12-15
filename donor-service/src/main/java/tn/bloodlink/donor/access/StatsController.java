package tn.bloodlink.donor.access;

import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.bloodlink.donor.reporting.AdminReporting;

/** Admin-only read endpoint, guarded by AccessFilter. */
@RestController
public class StatsController {
    private final AdminReporting reporting;

    public StatsController(AdminReporting reporting) { this.reporting = reporting; }

    @GetMapping("/api/v1/admin/stats")
    public Map<String, Object> stats() { return reporting.stats(); }
}
