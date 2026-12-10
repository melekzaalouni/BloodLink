package tn.bloodlink.donor.access;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.bloodlink.donor.domain.*;
import tn.bloodlink.donor.repository.BloodRequestRepository;

/**
 * Administrator statistics (route /api/v1/admin/stats, role ADMIN only, see AccessFilter). Everything is COUNTED from the tables of this service:
 * donors, donor profiles, appointments, blood requests, institutions, staff, account requests. Aggregates only: no donor name or e-mail is returned.
 * Not available here: blood stock (it lives in the stock service) and completed donations (an appointment is only BOOKED or CANCELLED).
 * Blood requests are tied to a hospital by name, appointments to a bank by name; rows whose name matches no validated institution are counted in "unmatched".
 */
@RestController
public class StatsController {
    public record Count(String key, long count) { }
    private final DonorLookupRepository donors;
    private final DonorProfileRepository profiles;
    private final AppointmentLookupRepository appointments;
    private final BloodRequestRepository bloodRequests;
    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final AccountRequestRepository accountRequests;

    public StatsController(DonorLookupRepository donors, DonorProfileRepository profiles, AppointmentLookupRepository appointments, BloodRequestRepository bloodRequests,
            PlaceRepository places, StaffMemberRepository staff, AccountRequestRepository accountRequests) {
        this.donors = donors; this.profiles = profiles; this.appointments = appointments; this.bloodRequests = bloodRequests;
        this.places = places; this.staff = staff; this.accountRequests = accountRequests;
    }

    @GetMapping("/api/v1/admin/stats")
    public Map<String, Object> stats() {
        List<Donor> ds = donors.findAll();
        List<DonorProfile> ps = profiles.findAll();
        List<Appointment> aps = appointments.findAll();
        List<BloodRequest> brs = bloodRequests.findAll();
        List<Place> pls = places.findAll();
        List<StaffMember> sts = staff.findAll();
        List<AccountRequest> reqs = accountRequests.findAll();

        Map<Long, String> cityOfDonor = new HashMap<>();
        ps.forEach(p -> cityOfDonor.put(p.getDonorId(), p.getCity()));
        Map<String, Place> hospitals = new HashMap<>(), banks = new HashMap<>();
        for (Place p : pls) (p.getKind() == Place.Kind.HOSPITAL ? hospitals : banks).put(p.getName().toLowerCase(), p);

        LocalDate today = LocalDate.now();
        long eligible = ds.stream().filter(d -> d.getLastDonation() == null || ChronoUnit.DAYS.between(d.getLastDonation(), today) >= 56).count();

        Map<String, Object> totals = new LinkedHashMap<>();
        totals.put("donors", ds.size());
        totals.put("donorsWithAccount", ps.size());
        totals.put("donorsEligibleToday", eligible);
        totals.put("hospitals", pls.stream().filter(p -> p.getKind() == Place.Kind.HOSPITAL).count());
        totals.put("banks", pls.stream().filter(p -> p.getKind() == Place.Kind.BANK).count());
        totals.put("staffActive", sts.stream().filter(StaffMember::isActive).count());
        totals.put("staffPending", sts.stream().filter(s -> !s.isActive()).count());
        totals.put("institutionRequestsPending", reqs.stream().filter(r -> r.getStatus() == AccountRequest.Status.PENDING).count());
        totals.put("bloodRequests", brs.size());
        totals.put("unitsRequested", brs.stream().mapToLong(BloodRequest::getUnits).sum());
        totals.put("appointmentsBooked", aps.stream().filter(a -> a.getStatus() == AppointmentStatus.BOOKED).count());
        totals.put("appointmentsCancelled", aps.stream().filter(a -> a.getStatus() == AppointmentStatus.CANCELLED).count());

        // per city
        Map<String, Map<String, Object>> regions = new TreeMap<>();
        java.util.function.Function<String, Map<String, Object>> reg = c -> regions.computeIfAbsent(c, k -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("city", k); m.put("donors", 0L); m.put("hospitals", 0L); m.put("banks", 0L); m.put("staff", 0L); m.put("bloodRequests", 0L); m.put("unitsRequested", 0L); m.put("appointmentsBooked", 0L);
            return m;
        });
        java.util.function.BiConsumer<Map<String, Object>, String> inc = (m, k) -> m.put(k, (Long) m.get(k) + 1);
        ds.forEach(d -> { String c = cityOfDonor.get(d.getId()); if (c != null) inc.accept(reg.apply(c), "donors"); });
        pls.forEach(p -> inc.accept(reg.apply(p.getCity()), p.getKind() == Place.Kind.HOSPITAL ? "hospitals" : "banks"));
        Map<String, String> cityOfPlace = pls.stream().collect(Collectors.toMap(p -> p.getKind() + ":" + p.getCode(), Place::getCity, (a, b) -> a));
        sts.stream().filter(StaffMember::isActive).forEach(s -> { String c = cityOfPlace.get(s.getRole() + ":" + s.getPlaceCode()); if (c != null) inc.accept(reg.apply(c), "staff"); });

        // per hospital
        long unmatchedRequests = 0;
        Map<String, Map<String, Object>> hos = new LinkedHashMap<>();
        for (Place p : pls) if (p.getKind() == Place.Kind.HOSPITAL) hos.put(p.getCode(), inst(p, sts));
        for (BloodRequest r : brs) {
            Place h = hospitals.get(String.valueOf(r.getHospitalName()).toLowerCase());
            if (h == null) { unmatchedRequests++; continue; }
            Map<String, Object> m = hos.get(h.getCode());
            m.put("bloodRequests", (Long) m.get("bloodRequests") + 1); m.put("unitsRequested", (Long) m.get("unitsRequested") + r.getUnits());
            Map<String, Object> rg = reg.apply(h.getCity()); rg.put("bloodRequests", (Long) rg.get("bloodRequests") + 1); rg.put("unitsRequested", (Long) rg.get("unitsRequested") + r.getUnits());
        }
        // per bank
        long unmatchedAppointments = 0;
        Map<String, Map<String, Object>> bks = new LinkedHashMap<>();
        for (Place p : pls) if (p.getKind() == Place.Kind.BANK) bks.put(p.getCode(), inst(p, sts));
        for (Appointment a : aps) {
            Place b = banks.get(String.valueOf(a.getBankName()).toLowerCase());
            if (b == null) { unmatchedAppointments++; continue; }
            Map<String, Object> m = bks.get(b.getCode());
            if (a.getStatus() == AppointmentStatus.BOOKED) { m.put("appointmentsBooked", (Long) m.get("appointmentsBooked") + 1); Map<String, Object> rg = reg.apply(b.getCity()); rg.put("appointmentsBooked", (Long) rg.get("appointmentsBooked") + 1); }
            else m.put("appointmentsCancelled", (Long) m.get("appointmentsCancelled") + 1);
        }

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("generatedAt", Instant.now().toString());
        out.put("totals", totals);
        out.put("regions", new ArrayList<>(regions.values()));
        out.put("hospitals", new ArrayList<>(hos.values()));
        out.put("banks", new ArrayList<>(bks.values()));
        Map<String, Object> people = new LinkedHashMap<>();
        people.put("donorsByBloodType", count(ds.stream().map(d -> d.getBloodType() == null ? "?" : d.getBloodType())));
        people.put("donorsByCity", count(ds.stream().map(d -> cityOfDonor.getOrDefault(d.getId(), ""))).stream().filter(c -> !c.key().isEmpty()).toList());
        people.put("donorsWithoutCity", ds.stream().filter(d -> !cityOfDonor.containsKey(d.getId())).count());
        people.put("newDonorsByMonth", months(ds.stream().map(Donor::getCreatedAt).toList()));
        people.put("staffByInstitution", count(sts.stream().filter(StaffMember::isActive).map(s -> s.getPlaceCode())));
        out.put("people", people);
        out.put("requestsByStatus", count(brs.stream().map(r -> String.valueOf(r.getStatus()))));
        out.put("requestsByBloodType", count(brs.stream().map(BloodRequest::getBloodType)));
        // trends over the last 12 months (all counted from the tables)
        Map<String, Object> trends = new LinkedHashMap<>();
        trends.put("newDonorsByMonth", months(ds.stream().map(Donor::getCreatedAt).toList(), 12));
        trends.put("bloodRequestsByMonth", months(brs.stream().map(BloodRequest::getCreatedAt).toList(), 12));
        trends.put("unitsRequestedByMonth", monthsSum(brs, 12));
        trends.put("appointmentsByMonth", months(aps.stream().filter(a -> a.getScheduledAt() != null).map(a -> a.getScheduledAt().toInstant(ZoneOffset.UTC)).toList(), 12));
        trends.put("appointmentsByWeekday", count(aps.stream().filter(a -> a.getScheduledAt() != null).map(a -> String.valueOf(a.getScheduledAt().getDayOfWeek().getValue()))));
        trends.put("appointmentsByHour", count(aps.stream().filter(a -> a.getScheduledAt() != null).map(a -> String.format("%02d", a.getScheduledAt().getHour()))));
        out.put("trends", trends);
        // blood type: donors available now versus units asked by hospitals
        Map<String, long[]> bt = new TreeMap<>();
        for (Donor d : ds) { long[] v = bt.computeIfAbsent(String.valueOf(d.getBloodType()), k -> new long[4]); v[0]++; if (d.getLastDonation() == null || ChronoUnit.DAYS.between(d.getLastDonation(), today) >= 56) v[1]++; }
        for (BloodRequest r : brs) { long[] v = bt.computeIfAbsent(String.valueOf(r.getBloodType()), k -> new long[4]); v[2]++; v[3] += r.getUnits(); }
        out.put("bloodTypes", bt.entrySet().stream().map(e -> Map.of("type", e.getKey(), "donors", e.getValue()[0], "eligible", e.getValue()[1], "requests", e.getValue()[2], "units", e.getValue()[3])).toList());
        out.put("appointmentsByStatus", count(aps.stream().map(a -> String.valueOf(a.getStatus()))));
        out.put("staffByRole", count(sts.stream().filter(StaffMember::isActive).map(StaffMember::getRole)));
        out.put("accountRequestsByStatus", count(reqs.stream().map(r -> String.valueOf(r.getStatus()))));
        out.put("unmatched", Map.of("bloodRequests", unmatchedRequests, "appointments", unmatchedAppointments));
        out.put("notAvailable", List.of("stock", "completedDonations"));
        return out;
    }

    private static Map<String, Object> inst(Place p, List<StaffMember> sts) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("code", p.getCode()); m.put("name", p.getName()); m.put("city", p.getCity());
        m.put("staff", sts.stream().filter(s -> s.isActive() && s.getRole().equals(p.getKind().name()) && s.getPlaceCode().equalsIgnoreCase(p.getCode())).count());
        m.put("staffPending", sts.stream().filter(s -> !s.isActive() && s.getRole().equals(p.getKind().name()) && s.getPlaceCode().equalsIgnoreCase(p.getCode())).count());
        if (p.getKind() == Place.Kind.HOSPITAL) { m.put("bloodRequests", 0L); m.put("unitsRequested", 0L); }
        else { m.put("appointmentsBooked", 0L); m.put("appointmentsCancelled", 0L); }
        return m;
    }

    private static List<Count> count(java.util.stream.Stream<String> s) {
        return s.collect(Collectors.groupingBy(k -> k, TreeMap::new, Collectors.counting())).entrySet().stream()
                .map(e -> new Count(e.getKey(), e.getValue())).sorted(Comparator.comparingLong(Count::count).reversed().thenComparing(Count::key)).toList();
    }

    /** The last 6 months, oldest first, zeros included. */
    private static List<Count> months(List<Instant> at) { return months(at, 6); }

    private static List<Count> monthsSum(List<BloodRequest> rs, int n) {
        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        Map<YearMonth, Long> by = rs.stream().filter(r -> r.getCreatedAt() != null).collect(Collectors.groupingBy(r -> YearMonth.from(r.getCreatedAt().atZone(ZoneOffset.UTC)), Collectors.summingLong(BloodRequest::getUnits)));
        List<Count> out = new ArrayList<>();
        for (int i = n - 1; i >= 0; i--) { YearMonth m = now.minusMonths(i); out.add(new Count(m.toString(), by.getOrDefault(m, 0L))); }
        return out;
    }

    private static List<Count> months(List<Instant> at, int n) {
        YearMonth now = YearMonth.now(ZoneOffset.UTC);
        Map<YearMonth, Long> by = at.stream().filter(Objects::nonNull).collect(Collectors.groupingBy(i -> YearMonth.from(i.atZone(ZoneOffset.UTC)), Collectors.counting()));
        List<Count> out = new ArrayList<>();
        for (int i = n - 1; i >= 0; i--) { YearMonth m = now.minusMonths(i); out.add(new Count(m.toString(), by.getOrDefault(m, 0L))); }
        return out;
    }
}
