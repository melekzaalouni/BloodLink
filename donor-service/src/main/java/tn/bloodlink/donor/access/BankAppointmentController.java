package tn.bloodlink.donor.access;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import tn.bloodlink.donor.appointments.AttendanceWorkflow;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;


/**
 * Appointments of ONE blood bank and the manager's validation (role BANK only, see AccessFilter).
 * - GET  /api/v1/bank-appointments?from=&to=        the bank's own appointments (calendar + list)
 * - POST /api/v1/bank-appointments/{id}/validate    {present}
 * present = true : +1 unit in this bank's stock for the donor's blood type, donor.lastDonation = appointment date
 *                  (the existing 56-day rule then blocks a new appointment), outcome PRESENT.
 * present = false: outcome ABSENT, nothing else changes.
 * The donor's name is shown automatically. The manager can click Valider (present) or Rejeter (absent) only on the day of the
 * reservation (Tunis calendar day), and only once per appointment. Times are Tunis time (the site books in Tunis wall-clock time).
 */
@RestController
public class BankAppointmentController {

    public record Row(Long id, LocalDateTime scheduledAt, String donorName, String donorCin, String bloodType, String state, boolean canValidate) { }
    public record Validate(Boolean present) { }

    private final AttendanceWorkflow attendance;

    public BankAppointmentController(AttendanceWorkflow attendance) { this.attendance = attendance; }

    @GetMapping("/api/v1/bank-appointments")
    public List<Row> list(@RequestAttribute("access.claims") AccessToken.Claims who,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        return attendance.list(who, from, to);
    }

    @PostMapping("/api/v1/bank-appointments/{id}/validate")
    public Row validate(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable Long id, @RequestBody Validate input) {
        return attendance.validate(who, id, input);
    }
}
