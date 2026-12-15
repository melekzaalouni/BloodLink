package tn.bloodlink.donor.access;

import tn.bloodlink.donor.integration.ProjectionRecorder;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;
import tn.bloodlink.donor.domain.Donor;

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
    static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    public record Row(Long id, LocalDateTime scheduledAt, String donorName, String donorCin, String bloodType, String state, boolean canValidate) { }
    public record Validate(Boolean present) { }

    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final BankAppointmentRepository appointments;
    private final DonorLookupRepository donors;
    private final DonationValidationRepository validations;
    private final BankStockRepository stocks;
    private final ProjectionRecorder projections;
    private final BankStockSeeder seeder;

    public BankAppointmentController(PlaceRepository places, StaffMemberRepository staff, BankAppointmentRepository appointments,
            DonorLookupRepository donors, DonationValidationRepository validations, BankStockRepository stocks, BankStockSeeder seeder, ProjectionRecorder projections) {
        this.projections = projections;
        this.places = places; this.staff = staff; this.appointments = appointments; this.donors = donors;
        this.validations = validations; this.stocks = stocks; this.seeder = seeder;
    }

    private Place bank(AccessToken.Claims who) {
        return places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, who.code())
                .or(() -> staff.findByRoleAndCodeIgnoreCase("BANK", who.code())
                        .flatMap(s -> places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, s.getPlaceCode())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a BANK account can use this route"));
    }

    static String state(Appointment a, String outcome, LocalDateTime now) {
        if (outcome != null) return outcome;
        if (a.getStatus() == AppointmentStatus.CANCELLED) return "CANCELLED";
        LocalDate day = a.getScheduledAt().toLocalDate(), today = now.toLocalDate();
        if (day.isAfter(today)) return "UPCOMING";
        return day.isEqual(today) ? "TO_VALIDATE" : "MISSED";
    }

    @GetMapping("/api/v1/bank-appointments")
    public List<Row> list(@RequestAttribute("access.claims") AccessToken.Claims who,
            @RequestParam(required = false) LocalDate from, @RequestParam(required = false) LocalDate to) {
        Place bank = bank(who);
        LocalDateTime now = LocalDateTime.now(TUNIS);
        LocalDate start = from != null ? from : now.toLocalDate().minusDays(30);
        LocalDate end = to != null ? to : now.toLocalDate().plusDays(60);
        if (end.isBefore(start) || end.isAfter(start.plusDays(366))) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid date range");
        List<Appointment> list = appointments.findByBankNameIgnoreCaseAndScheduledAtBetweenOrderByScheduledAt(
                bank.getName(), start.atStartOfDay(), end.plusDays(1).atStartOfDay());
        Map<Long, Donor> byId = donors.findAllById(list.stream().map(Appointment::getDonorId).distinct().toList())
                .stream().collect(Collectors.toMap(Donor::getId, Function.identity()));
        Map<Long, String> outcomes = list.isEmpty() ? Map.of() : validations.findByAppointmentIdIn(list.stream().map(Appointment::getId).toList())
                .stream().collect(Collectors.toMap(DonationValidation::getAppointmentId, DonationValidation::getOutcome));
        return list.stream().map(a -> {
            Donor d = byId.get(a.getDonorId());
            String st = state(a, outcomes.get(a.getId()), now);
            return new Row(a.getId(), a.getScheduledAt(), d != null ? d.getFullName() : "?", d != null ? d.getCin() : null, d != null ? d.getBloodType() : null, st, "TO_VALIDATE".equals(st));
        }).toList();
    }

    @PostMapping("/api/v1/bank-appointments/{id}/validate")
    @Transactional
    public Row validate(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable Long id, @RequestBody Validate v) {
        Place bank = bank(who);
        if (v == null || v.present() == null)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "present is required (true = Valider, false = Rejeter)");
        Appointment a = appointments.findLockedById(id)
                .filter(x -> x.getBankName().equalsIgnoreCase(bank.getName()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found at this blood bank"));
        if (a.getStatus() == AppointmentStatus.CANCELLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This appointment was cancelled");
        if (validations.findByAppointmentId(id).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This appointment was already validated");
        LocalDateTime now = LocalDateTime.now(TUNIS);
        // Valider and Rejeter work only on the day of the reservation (Tunis calendar day), not before and not after
        if (!a.getScheduledAt().toLocalDate().isEqual(now.toLocalDate()))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "An appointment can be validated or rejected only on the day of the reservation");
        Donor donor = donors.findById(a.getDonorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor not found"));
        if (v.present()) {
            String bt = donor.getBloodType();
            if (bt == null || bt.isBlank())
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The donor has no blood type, cannot add to the stock");
            seeder.ensureRows(bank.getCode());
            BankStock s = stocks.findLockedByPlaceCodeIgnoreCaseAndBloodType(bank.getCode(), bt.strip().toUpperCase()).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unknown blood type " + bt));
            s.changeUnits(1);
            projections.stock(stocks.save(s));
            LocalDate day = a.getScheduledAt().toLocalDate();
            if (donor.getLastDonation() == null || donor.getLastDonation().isBefore(day)) {
                donor.setLastDonation(day);
                donors.save(donor);
            }
        }
        validations.save(new DonationValidation(a.getId(), donor.getId(), bank.getCode(),
                v.present() ? DonationValidation.PRESENT : DonationValidation.ABSENT, who.code()));
        return new Row(a.getId(), a.getScheduledAt(), donor.getFullName(), donor.getCin(), donor.getBloodType(),
                v.present() ? DonationValidation.PRESENT : DonationValidation.ABSENT, false);
    }
}
