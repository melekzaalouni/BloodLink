package tn.bloodlink.donor.appointments;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tn.bloodlink.donor.access.AccessToken;
import tn.bloodlink.donor.access.BankAppointmentController.Row;
import tn.bloodlink.donor.access.BankAppointmentController.Validate;
import tn.bloodlink.donor.access.BankAppointmentRepository;
import tn.bloodlink.donor.access.DonationValidation;
import tn.bloodlink.donor.access.DonationValidationRepository;
import tn.bloodlink.donor.access.DonorLookupRepository;
import tn.bloodlink.donor.access.InstitutionAccess;
import tn.bloodlink.donor.access.Place;
import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;
import tn.bloodlink.donor.domain.Donor;
import tn.bloodlink.donor.stock.BankInventory;

/** Lists one bank's bookings and records attendance with stock and eligibility updates. */
@Service
public class AttendanceWorkflow {
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    private final InstitutionAccess institutions;
    private final BankAppointmentRepository appointments;
    private final DonorLookupRepository donors;
    private final DonationValidationRepository validations;
    private final BankInventory inventory;

    public AttendanceWorkflow(InstitutionAccess institutions, BankAppointmentRepository appointments,
            DonorLookupRepository donors, DonationValidationRepository validations, BankInventory inventory) {
        this.institutions = institutions;
        this.appointments = appointments;
        this.donors = donors;
        this.validations = validations;
        this.inventory = inventory;
    }

    static String state(Appointment a, String outcome, LocalDateTime now) {
        if (outcome != null) return outcome;
        if (a.getStatus() == AppointmentStatus.CANCELLED) return "CANCELLED";
        LocalDate day = a.getScheduledAt().toLocalDate(), today = now.toLocalDate();
        if (day.isAfter(today)) return "UPCOMING";
        return day.isEqual(today) ? "TO_VALIDATE" : "MISSED";
    }

    public List<Row> list(AccessToken.Claims who,
            LocalDate from, LocalDate to) {
        Place bank = institutions.require(who, Place.Kind.BANK);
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

    @Transactional
    public Row validate(AccessToken.Claims who, Long id, Validate v) {
        Place bank = institutions.require(who, Place.Kind.BANK);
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
            if (!inventory.adjust(bank.getCode(), BankInventory.normalizeType(bt), 1).applied()) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY, "Unknown blood type " + bt);
            }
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
