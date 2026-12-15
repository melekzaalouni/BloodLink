package tn.bloodlink.donor.access;

import tn.bloodlink.donor.integration.ProjectionRecorder;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.bloodlink.donor.access.BankRequestController.Create;
import tn.bloodlink.donor.access.BankRequestController.View;
import tn.bloodlink.donor.domain.BloodRequest;
import tn.bloodlink.donor.repository.BloodRequestRepository;

@Service
public class BankRequestWorkflow {
    record Reservation(View request, String bloodType, int available) { }

    private static final Set<String> TYPES = Set.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private static final int MAX_UNITS = 50;

    private final BankRequestRepository requests;
    private final PlaceRepository places;
    private final StaffMemberRepository staff;
    private final BankStockRepository stocks;
    private final ProjectionRecorder projections;
    private final BankStockSeeder seeder;
    private final BloodRequestRepository bloodRequests;

    public BankRequestWorkflow(BankRequestRepository requests, PlaceRepository places, StaffMemberRepository staff,
            BankStockRepository stocks, BankStockSeeder seeder, BloodRequestRepository bloodRequests, ProjectionRecorder projections) {
        this.projections = projections;
        this.requests = requests; this.places = places; this.staff = staff;
        this.stocks = stocks; this.seeder = seeder; this.bloodRequests = bloodRequests;
    }

    /** The institution (hospital or bank) the caller belongs to: the account itself, or the institution of a staff member. */
    private Place institution(AccessToken.Claims who, Place.Kind kind) {
        return places.findByKindAndCodeIgnoreCase(kind, who.code())
                .or(() -> staff.findByRoleAndCodeIgnoreCase(kind.name(), who.code())
                        .flatMap(s -> places.findByKindAndCodeIgnoreCase(kind, s.getPlaceCode())))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Only a " + kind + " account can use this route"));
    }

    @Transactional
    public View create(AccessToken.Claims who, Create c) {
        Place hospital = institution(who, Place.Kind.HOSPITAL);
        if (c == null) throw bad("form is required");
        Place bank = c.bankCode() == null ? null
                : places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, c.bankCode().strip()).orElse(null);
        if (bank == null) throw bad("unknown blood bank");
        String bt = c.bloodType() == null ? "" : c.bloodType().strip().toUpperCase();
        if (!TYPES.contains(bt)) throw bad("bloodType must be one of the 8 blood types");
        int units = c.units() == null ? 0 : c.units();
        if (units < 1 || units > MAX_UNITS) throw bad("units must be between 1 and " + MAX_UNITS);
        BankRequest r = requests.save(new BankRequest(hospital.getCode(), bank.getCode(), bt, units));
        // The donors nearby see the same need as an open request; it closes when the bank delivers.
        BloodRequest appeal = new BloodRequest(hospital.getName(), bt, units, "PENDING");
        appeal.setExternalRef(r.getId());
        bloodRequests.save(appeal);
        projections.request(r);
        return view(r, hospital, bank);
    }

    /** A hospital sees its own requests, a bank the requests sent to it. Newest first. */
    public List<View> list(AccessToken.Claims who) {
        if ("HOSPITAL".equals(who.role())) {
            Place h = institution(who, Place.Kind.HOSPITAL);
            return requests.findByHospitalCodeIgnoreCaseOrderByCreatedAtDesc(h.getCode()).stream().map(r -> view(r, null, null)).toList();
        }
        Place b = institution(who, Place.Kind.BANK);
        return requests.findByBankCodeIgnoreCaseOrderByCreatedAtDesc(b.getCode()).stream().map(r -> view(r, null, null)).toList();
    }

    @Transactional
    public Reservation accept(AccessToken.Claims who, long id) {
        BankRequest r = own(who, id);
        if (r.getStatus() != BankRequest.State.SENT) throw conflict("Only a waiting request can be accepted");
        seeder.ensureRows(r.getBankCode());
        BankStock s = stocks.findLockedByPlaceCodeIgnoreCaseAndBloodType(r.getBankCode(), r.getBloodType()).orElse(null);
        int available = s == null ? 0 : s.getUnits();
        if (available < r.getUnits())
            return new Reservation(null, r.getBloodType(), available);
        s.changeUnits(-r.getUnits()); // the units are reserved for this hospital
        projections.stock(stocks.save(s));
        r.moveTo(BankRequest.State.ACCEPTED);
        BankRequest saved = requests.save(r);
        projections.request(saved);
        return new Reservation(view(saved, null, null), null, 0);
    }

    @Transactional
    public View refuse(AccessToken.Claims who, long id) {
        BankRequest r = own(who, id);
        if (r.getStatus() != BankRequest.State.SENT) throw conflict("Only a waiting request can be refused");
        r.moveTo(BankRequest.State.REFUSED);
        BankRequest saved = requests.save(r);
        projections.request(saved);
        return view(saved, null, null);
    }

    @Transactional
    public View deliver(AccessToken.Claims who, long id) {
        BankRequest r = own(who, id);
        if (r.getStatus() != BankRequest.State.ACCEPTED) throw conflict("Only an accepted request can be delivered");
        r.moveTo(BankRequest.State.DELIVERED);
        BankRequest saved = requests.save(r);
        projections.request(saved);
        // The need is met: the open request shown to the donors nearby is closed.
        bloodRequests.findByExternalRef(r.getId()).forEach(a -> {
            if ("PENDING".equals(a.getStatus())) { a.setStatus("SATISFIED"); bloodRequests.save(a); }
        });
        return view(saved, null, null);
    }

    private BankRequest own(AccessToken.Claims who, long id) {
        Place bank = institution(who, Place.Kind.BANK);
        BankRequest r = requests.findLockedById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Request not found"));
        if (!r.getBankCode().equalsIgnoreCase(bank.getCode()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This request is for another blood bank");
        return r;
    }

    private View view(BankRequest r, Place hospital, Place bank) {
        Place h = hospital != null ? hospital : places.findByKindAndCodeIgnoreCase(Place.Kind.HOSPITAL, r.getHospitalCode()).orElse(null);
        Place b = bank != null ? bank : places.findByKindAndCodeIgnoreCase(Place.Kind.BANK, r.getBankCode()).orElse(null);
        return new View(r.getId(), r.getHospitalCode(), h == null ? r.getHospitalCode() : h.getName(), h == null ? null : h.getCity(),
                r.getBankCode(), b == null ? r.getBankCode() : b.getName(), b == null ? null : b.getCity(),
                r.getBloodType(), r.getUnits(), r.getStatus().name(), r.getCreatedAt());
    }

    private static ResponseStatusException bad(String m) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, m); }
    private static ResponseStatusException conflict(String m) { return new ResponseStatusException(HttpStatus.CONFLICT, m); }
}
