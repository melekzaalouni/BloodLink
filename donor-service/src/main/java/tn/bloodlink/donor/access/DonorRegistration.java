package tn.bloodlink.donor.access;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.server.ResponseStatusException;
import tn.bloodlink.donor.dto.DonorRequest;
import tn.bloodlink.donor.dto.DonorResponse;
import tn.bloodlink.donor.service.DonorService;

@Service
public class DonorRegistration {
    public record Registered(Long id, String code, String city) { }

    private final DonorService donors;
    private final DonorProfileRepository profiles;
    private final CredentialRepository credentials;
    private final PasswordHasher hasher;
    private final NotificationService notices;

    public DonorRegistration(DonorService donors, DonorProfileRepository profiles, CredentialRepository credentials,
            PasswordHasher hasher, NotificationService notices) {
        this.donors = donors;
        this.profiles = profiles;
        this.credentials = credentials;
        this.hasher = hasher;
        this.notices = notices;
    }

    /** An anonymous signup can create a new account, never claim an existing donor ID. */
    @Transactional
    public Registered register(DonorRequest request, String city, String password) {
        double[] xy = TunisianCities.find(city).orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown city"));
        DonorResponse donor = donors.create(request);
        String code = "D-" + (1000 + donor.id());
        profiles.save(new DonorProfile(donor.id(), code, city, xy[0], xy[1]));
        credentials.save(new Credential("DONOR", code, hasher.hash(password)));
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCommit() {
                notices.accountCreated(donor.email(), donor.fullName(), code, "donneur", false);
            }
        });
        return new Registered(donor.id(), code, city);
    }
}
