package tn.bloodlink.donor.access;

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
 * - POST /api/v1/bank-appointments/{id}/validate    {donorName, present}
 * present = true : +1 unit in this bank's stock for the donor's blood type, donor.lastDonation = appointment date
 *                  (the existing 56-day rule then blocks a new appointment), outcome PRESENT.
 * present = false: outcome ABSENT, nothing else changes.
 * The manager can answer only once the appointment time has come, only once per appointment, and must type
 * the donor's name (case and accents ignored). Times are Tunis time (the site books in Tunis wall-clock time).
 */
@RestController
public class BankAppointmentController {
    static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    public record Row(Long id, LocalDateTime scheduledAt, String donorName, String bloodType, String state, boolean canValidate) { }
    public record Validate(String donorName, Boolean present) { }

    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final BankAppointmentRepository appointments;
    private final DonorLookupRepository donors;
    private final DonationValidationRepository validations;
    private final BankStockRepository stocks;
    private final BankStockSeeder seeder;

    public BankAppointmentController(PlaceRepository places, StaffMemberRepository staff, BankAppointmentRepository appointments,
            DonorLookupRepository donors, DonationValidationRepository validations, BankStockRepository stocks, BankStockSeeder seeder) {
        this.places = places; this.staff = staff; this.appointments = appointments; this.donors = donors;
        this.validations = validations; this.stocks = stocks; this.seeder = seeder;
    }

    private Place bank(AccessToken.Claims who) {
        return places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, who.code())
                .or(() -> staff.findByRoleAndCodeIgnoreCase("BANK", who.code())
                        .flatMap(s -> places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, s.getPlaceCode())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a BANK account can use this route"));
    }

    static String norm(String s) {
        if (s == null) return "";
        String n = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        return n.trim().replaceAll("\\s+", " ").toLowerCase(java.util.Locale.ROOT);
    }

    static String state(Appointment a, String outcome, LocalDateTime now) {
        if (outcome != null) return outcome;
        if (a.getStatus() == AppointmentStatus.CANCELLED) return "CANCELLED";
        return a.getScheduledAt().isAfter(now) ? "UPCOMING" : "TO_VALIDATE";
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
            return new Row(a.getId(), a.getScheduledAt(), d != null ? d.getFullName() : "?", d != null ? d.getBloodType() : null, st, "TO_VALIDATE".equals(st));
        }).toList();
    }

    @PostMapping("/api/v1/bank-appointments/{id}/validate")
    @Transactional
    public Row validate(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable Long id, @RequestBody Validate v) {
        Place bank = bank(who);
        if (v == null || v.present() == null || v.donorName() == null || v.donorName().isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "donorName and present are required");
        Appointment a = appointments.findById(id)
                .filter(x -> x.getBankName().equalsIgnoreCase(bank.getName()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Appointment not found at this blood bank"));
        if (a.getStatus() == AppointmentStatus.CANCELLED)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This appointment was cancelled");
        if (validations.findByAppointmentId(id).isPresent())
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This appointment was already validated");
        LocalDateTime now = LocalDateTime.now(TUNIS);
        if (a.getScheduledAt().isAfter(now))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The appointment time has not come yet");
        Donor donor = donors.findById(a.getDonorId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor not found"));
        if (!norm(donor.getFullName()).equals(norm(v.donorName())))
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The name does not match the donor of this appointment");
        if (v.present()) {
            String bt = donor.getBloodType();
            if (bt == null || bt.isBlank())
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "The donor has no blood type, cannot add to the stock");
            seeder.ensureRows(bank.getCode());
            BankStock s = stocks.findByPlaceCodeIgnoreCaseAndBloodType(bank.getCode(), bt.strip().toUpperCase()).orElseThrow(
                    () -> new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unknown blood type " + bt));
            s.changeUnits(1);
            stocks.save(s);
            LocalDate day = a.getScheduledAt().toLocalDate();
            if (donor.getLastDonation() == null || donor.getLastDonation().isBefore(day)) {
                donor.setLastDonation(day);
                donors.save(donor);
            }
        }
        validations.save(new DonationValidation(a.getId(), donor.getId(), bank.getCode(),
                v.present() ? DonationValidation.PRESENT : DonationValidation.ABSENT, who.code()));
        return new Row(a.getId(), a.getScheduledAt(), donor.getFullName(), donor.getBloodType(),
                v.present() ? DonationValidation.PRESENT : DonationValidation.ABSENT, false);
    }
}
