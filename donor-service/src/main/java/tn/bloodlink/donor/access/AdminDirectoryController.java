package tn.bloodlink.donor.access;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.Donor;

/**
 * Read-only lists for the administrator (role ADMIN, see AccessFilter "/api/v1/admin/"): donors, hospitals and blood banks kept apart,
 * by region, with the detail of one donor or one institution. Nothing here changes data.
 *   GET /api/v1/admin/donors?region=            region empty or "all" = every donor
 *   GET /api/v1/admin/donors/{id}               full detail: info, number of donations and where, appointments
 *   GET /api/v1/admin/places?kind=&region=      hospitals or blood banks of a region
 *   GET /api/v1/admin/places/{kind}/{code}      one institution with its staff (doctors / managers), stock for a bank, counters
 */
@RestController
public class AdminDirectoryController {
    static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    public record DonorRow(Long id, String fullName, String cin, Integer age, String bloodType, String region) { }
    public record Visit(Long appointmentId, String bank, LocalDateTime scheduledAt, String status, String outcome) { }
    public record DonorDetail(Long id, String code, String fullName, String cin, String email, String phone, LocalDate birthDate, Integer age, String bloodType,
            String region, LocalDate lastDonation, java.time.Instant createdAt, int donationsCount, List<Visit> donations, List<Visit> appointments) { }
    public record PlaceRow(String code, String name, String city, int staffCount) { }
    public record StaffRow(String code, String fullName, String cin, String email, String status) { }
    public record StockRow(String bloodType, int units, int threshold) { }
    public record PlaceDetail(String kind, String code, String name, String city, String contactEmail, List<StaffRow> staff, List<StockRow> stock,
            long appointmentsTotal, long donationsValidated, long requestsTotal) { }

    private final DonorLookupRepository donors;
    private final DonorProfileRepository profiles;
    private final BankAppointmentRepository appointments;
    private final DonationValidationRepository validations;
    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final BankStockRepository stocks;
    private final BankStockSeeder seeder;
    private final BankRequestRepository requests;

    public AdminDirectoryController(DonorLookupRepository donors, DonorProfileRepository profiles, BankAppointmentRepository appointments,
            DonationValidationRepository validations, PlaceRepository places, StaffMemberRepository staff, BankStockRepository stocks,
            BankStockSeeder seeder, BankRequestRepository requests) {
        this.donors = donors; this.profiles = profiles; this.appointments = appointments; this.validations = validations; this.places = places;
        this.staff = staff; this.stocks = stocks; this.seeder = seeder; this.requests = requests;
    }

    private static boolean all(String region) {
        return region == null || region.isBlank() || "all".equalsIgnoreCase(region.strip()) || "tous".equalsIgnoreCase(region.strip());
    }

    private static Integer age(LocalDate birth) {
        return birth == null ? null : Period.between(birth, LocalDate.now(TUNIS)).getYears();
    }

    @GetMapping("/api/v1/admin/donors")
    public List<DonorRow> donors(@RequestParam(required = false) String region) {
        Map<Long, String> city = profiles.findAll().stream().collect(Collectors.toMap(DonorProfile::getDonorId, DonorProfile::getCity, (a, b) -> a));
        return donors.findAll().stream()
                .map(d -> new DonorRow(d.getId(), d.getFullName(), d.getCin(), age(d.getBirthDate()), d.getBloodType(), city.get(d.getId())))
                .filter(r -> all(region) || (r.region() != null && r.region().equalsIgnoreCase(region.strip())))
                .sorted(Comparator.comparing(DonorRow::fullName, String.CASE_INSENSITIVE_ORDER)).toList();
    }

    @GetMapping("/api/v1/admin/donors/{id}")
    public DonorDetail donor(@PathVariable Long id) {
        Donor d = donors.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Donor not found"));
        DonorProfile p = profiles.findByDonorId(id).orElse(null);
        Map<Long, String> outcome = validations.findByDonorId(id).stream().collect(Collectors.toMap(DonationValidation::getAppointmentId, DonationValidation::getOutcome, (a, b) -> a));
        List<Visit> all = appointments.findByDonorIdOrderByScheduledAtDesc(id).stream()
                .map(a -> new Visit(a.getId(), a.getBankName(), a.getScheduledAt(), a.getStatus().name(), outcome.get(a.getId()))).toList();
        List<Visit> done = all.stream().filter(v -> DonationValidation.PRESENT.equals(v.outcome())).toList();
        return new DonorDetail(d.getId(), p == null ? null : p.getCode(), d.getFullName(), d.getCin(), d.getEmail(), d.getPhone(), d.getBirthDate(), age(d.getBirthDate()),
                d.getBloodType(), p == null ? null : p.getCity(), d.getLastDonation(), d.getCreatedAt(), done.size(), done, all);
    }

    @GetMapping("/api/v1/admin/places")
    public List<PlaceRow> places(@RequestParam String kind, @RequestParam(required = false) String region) {
        Place.Kind k = kind(kind);
        return places.findByKindOrderByName(k).stream().filter(p -> all(region) || p.getCity().equalsIgnoreCase(region.strip()))
                .map(p -> new PlaceRow(p.getCode(), p.getName(), p.getCity(), staff.findByRoleAndPlaceCodeIgnoreCase(k.name(), p.getCode()).size())).toList();
    }

    @GetMapping("/api/v1/admin/places/{kind}/{code}")
    public PlaceDetail place(@PathVariable String kind, @PathVariable String code) {
        Place.Kind k = kind(kind);
        Place p = places.findByKindAndCodeIgnoreCase(k, code).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Institution not found"));
        List<StaffRow> people = staff.findByRoleAndPlaceCodeIgnoreCase(k.name(), p.getCode()).stream()
                .map(s -> new StaffRow(s.getCode(), s.getFullName(), s.getCin(), s.getEmail(), s.getStatus())).toList();
        List<StockRow> stock = List.of();
        long appts = 0, done = 0, reqs;
        if (k == Place.Kind.BANK) {
            seeder.ensureRows(p.getCode());
            stock = stocks.findByPlaceCodeIgnoreCase(p.getCode()).stream().sorted(Comparator.comparing(BankStock::getBloodType))
                    .map(s -> new StockRow(s.getBloodType(), s.getUnits(), s.getThreshold())).toList();
            appts = appointments.countByBankNameIgnoreCase(p.getName());
            done = validations.countByBankCodeIgnoreCaseAndOutcome(p.getCode(), DonationValidation.PRESENT);
            reqs = requests.findByBankCodeIgnoreCaseOrderByCreatedAtDesc(p.getCode()).size();
        } else {
            reqs = requests.findByHospitalCodeIgnoreCaseOrderByCreatedAtDesc(p.getCode()).size();
        }
        return new PlaceDetail(k.name(), p.getCode(), p.getName(), p.getCity(), p.getContactEmail(), people, stock, appts, done, reqs);
    }

    private static Place.Kind kind(String k) {
        try { return Place.Kind.valueOf(String.valueOf(k).toUpperCase()); } catch (IllegalArgumentException e) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "kind must be HOSPITAL or BANK"); }
    }
}
