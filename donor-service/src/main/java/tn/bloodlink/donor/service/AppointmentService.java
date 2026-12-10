package tn.bloodlink.donor.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.bloodlink.donor.access.AppointmentLookupRepository;
import tn.bloodlink.donor.access.BankStockRepository;
import tn.bloodlink.donor.access.BankStockSeeder;
import tn.bloodlink.donor.access.Place;
import tn.bloodlink.donor.access.PlaceRepository;
import tn.bloodlink.donor.domain.Appointment;
import tn.bloodlink.donor.domain.AppointmentStatus;
import tn.bloodlink.donor.domain.Donor;
import tn.bloodlink.donor.dto.AppointmentRequest;
import tn.bloodlink.donor.dto.AppointmentResponse;
import tn.bloodlink.donor.exception.BusinessRuleException;
import tn.bloodlink.donor.exception.ConflictException;
import tn.bloodlink.donor.exception.NotFoundException;
import tn.bloodlink.donor.repository.AppointmentRepository;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AppointmentService {

    /** R3 : minimum 56 jours entre deux dons. */
    static final int MIN_DAYS_BETWEEN_DONATIONS = 56;

    /**
     * V7 : au-dessus de ce nombre d'unités d'un groupe dans une banque, cette banque n'a plus
     * besoin de donneurs de ce groupe pour le moment (« Stock suffisant ») et la réservation
     * y est refusée pour ce groupe. Les autres banques restent disponibles.
     */
    static final int STOCK_CAP_UNITS = 50;

    private final AppointmentRepository appointments;
    private final DonorService donorService;
    private final AppointmentLookupRepository slots;
    private final PlaceRepository places;
    private final BankStockRepository stocks;
    private final BankStockSeeder seeder;
    private final tn.bloodlink.donor.access.NotificationService notices;
    private final tn.bloodlink.donor.access.DonorRegionPolicy donorRegions;

    public AppointmentService(AppointmentRepository appointments, DonorService donorService, AppointmentLookupRepository slots,
            PlaceRepository places, BankStockRepository stocks, BankStockSeeder seeder, tn.bloodlink.donor.access.NotificationService notices,
            tn.bloodlink.donor.access.DonorRegionPolicy donorRegions) {
        this.appointments = appointments;
        this.donorService = donorService;
        this.slots = slots;
        this.places = places;
        this.stocks = stocks;
        this.seeder = seeder;
        this.notices = notices;
        this.donorRegions = donorRegions;
    }

    @Transactional
    public AppointmentResponse book(Long donorId, AppointmentRequest req) {
        Donor donor = donorService.find(donorId); // 404 si inconnu
        checkEligibility(donor.getLastDonation(), req.scheduledAt().toLocalDate());
        checkRegion(donorId, req.bankName());
        checkStockCap(donor.getBloodType(), req.bankName());
        // Créneau déjà pris dans ce centre : refus côté serveur (409), pas seulement dans le site.
        if (!takenAt(req.bankName(), req.scheduledAt(), null).isEmpty()) {
            throw new ConflictException("This time slot is already booked at this blood bank");
        }
        Appointment a = new Appointment(donorId, req.bankName(), req.scheduledAt());
        Appointment saved = appointments.save(a);
        // Confirmation e-mail to the donor and to the bank (fire-and-forget: never blocks the booking).
        String bankEmail = places.findByKindAndNameIgnoreCase(Place.Kind.BANK, req.bankName()).map(Place::getContactEmail).orElse(null);
        notices.appointmentBooked(donor.getEmail(), donor.getFullName(), donor.getCin(), bankEmail, req.bankName(), req.scheduledAt());
        return AppointmentResponse.from(saved);
    }

    /** V7 : déplacer un rendez-vous (autre jour/heure, éventuellement autre banque). */
    @Transactional
    public AppointmentResponse reschedule(Long donorId, Long appointmentId, AppointmentRequest req) {
        Donor donor = donorService.find(donorId); // 404 si inconnu
        Appointment a = own(donorId, appointmentId);
        if (a.getStatus() == AppointmentStatus.CANCELLED) {
            throw new BusinessRuleException("A cancelled appointment cannot be changed");
        }
        checkEligibility(donor.getLastDonation(), req.scheduledAt().toLocalDate());
        checkRegion(donorId, req.bankName());
        checkStockCap(donor.getBloodType(), req.bankName());
        if (!takenAt(req.bankName(), req.scheduledAt(), a.getId()).isEmpty()) {
            throw new ConflictException("This time slot is already booked at this blood bank");
        }
        a.setBankName(req.bankName());
        a.setScheduledAt(req.scheduledAt());
        return AppointmentResponse.from(appointments.save(a));
    }

    /** V7 : annuler un rendez-vous. Le créneau redevient libre pour tout le monde. */
    @Transactional
    public AppointmentResponse cancel(Long donorId, Long appointmentId) {
        donorService.find(donorId); // 404 si inconnu
        Appointment a = own(donorId, appointmentId);
        a.setStatus(AppointmentStatus.CANCELLED);
        return AppointmentResponse.from(appointments.save(a));
    }

    @Transactional(readOnly = true)
    public List<AppointmentResponse> list(Long donorId) {
        donorService.find(donorId); // 404 si inconnu
        return appointments.findByDonorId(donorId).stream()
                .map(AppointmentResponse::from)
                .toList();
    }

    /** Le rendez-vous existe et appartient bien à ce donneur. */
    private Appointment own(Long donorId, Long appointmentId) {
        return appointments.findById(appointmentId)
                .filter(a -> a.getDonorId().equals(donorId))
                .orElseThrow(() -> new NotFoundException("Appointment " + appointmentId + " not found"));
    }

    private List<Appointment> takenAt(String bankName, java.time.LocalDateTime at, Long exceptId) {
        return slots.findByBankNameAndStatusAndScheduledAtBetween(bankName, AppointmentStatus.BOOKED, at, at)
                .stream().filter(x -> exceptId == null || !x.getId().equals(exceptId)).toList();
    }

    /**
     * V7 : si la banque a déjà assez de stock du groupe du donneur (>= STOCK_CAP_UNITS),
     * elle n'a pas besoin de son don pour le moment : 422. Banque inconnue du registre :
     * pas de règle (le comportement d'avant ne change pas).
     */
    /** The donor can only book in their own region and the 2 nearest ones (same rule as the bank lists). Donors without a known region keep the old behaviour. */
    private void checkRegion(Long donorId, String bankName) {
        java.util.Set<String> ok = donorRegions.allowedRegionsByDonorId(donorId);
        if (ok.isEmpty()) return;
        places.findByKindAndNameIgnoreCase(Place.Kind.BANK, bankName).ifPresent(bank -> {
            if (bank.getCity() == null || !ok.contains(bank.getCity().toLowerCase()))
                throw new BusinessRuleException("This blood bank is outside your regions");
        });
    }

    private void checkStockCap(String bloodType, String bankName) {
        if (bloodType == null || bloodType.isBlank()) return;
        places.findByKindAndNameIgnoreCase(Place.Kind.BANK, bankName).ifPresent(bank -> {
            seeder.ensureRows(bank.getCode());
            stocks.findByPlaceCodeIgnoreCaseAndBloodType(bank.getCode(), bloodType).ifPresent(s -> {
                if (s.getUnits() >= STOCK_CAP_UNITS) {
                    throw new BusinessRuleException(
                            "Stock sufficient at this blood bank for blood type " + bloodType + " (" + STOCK_CAP_UNITS + "+ units)");
                }
            });
        });
    }

    /** Règle pure (sans base, sans Spring) : facile à tester. */
    static void checkEligibility(LocalDate lastDonation, LocalDate appointmentDate) {
        if (lastDonation != null
                && ChronoUnit.DAYS.between(lastDonation, appointmentDate) < MIN_DAYS_BETWEEN_DONATIONS) {
            throw new BusinessRuleException("A donor must wait 56 days between two donations");
        }
    }
}
