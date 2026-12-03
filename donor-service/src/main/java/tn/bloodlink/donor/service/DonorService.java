package tn.bloodlink.donor.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tn.bloodlink.donor.access.StaffMemberRepository;
import tn.bloodlink.donor.domain.Donor;
import tn.bloodlink.donor.dto.DonorRequest;
import tn.bloodlink.donor.dto.DonorResponse;
import tn.bloodlink.donor.exception.ConflictException;
import tn.bloodlink.donor.exception.NotFoundException;
import tn.bloodlink.donor.repository.DonorRepository;

@Service
public class DonorService {

    private final DonorRepository donors;

    /** Staff accounts are checked too, so one CIN belongs to one person only. Optional so the unit test can build the service alone. */
    @Autowired(required = false)
    private StaffMemberRepository staff;

    /** New donors must give a CIN (true by default). Old donors without CIN keep working. */
    @Value("${bloodlink.access.cin-required:true}")
    private boolean cinRequired;

    public DonorService(DonorRepository donors) {
        this.donors = donors;
    }

    @Transactional
    public DonorResponse create(DonorRequest req) {
        // R2 : e-mail unique
        if (donors.existsByEmail(req.email())) {
            throw new ConflictException("Email already used: " + req.email());
        }
        String cin = blankToNull(req.cin());
        if (cin == null && cinRequired) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cin is required (8 digits)");
        if (cin != null && (donors.existsByCin(cin) || (staff != null && staff.existsByCin(cin)))) {
            throw new ConflictException("CIN already used");
        }
        Donor donor = new Donor(req.fullName(), req.email(), req.phone(), req.bloodType(), req.lastDonation());
        donor.setCin(cin);
        donor.setBirthDate(req.birthDate());
        return DonorResponse.from(donors.save(donor));
    }

    @Transactional(readOnly = true)
    public DonorResponse get(Long id) {
        return DonorResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public Page<DonorResponse> list(Pageable pageable) {
        return donors.findAll(pageable).map(DonorResponse::from);
    }

    @Transactional
    public DonorResponse update(Long id, DonorRequest req) {
        Donor donor = find(id);
        if (donors.existsByEmailAndIdNot(req.email(), id)) {
            throw new ConflictException("Email already used: " + req.email());
        }
        donor.setFullName(req.fullName());
        donor.setEmail(req.email());
        donor.setPhone(req.phone());
        donor.setBloodType(req.bloodType());
        donor.setLastDonation(req.lastDonation());
        // the CIN can be added (or kept) but not silently replaced by another one
        String cin = blankToNull(req.cin());
        if (cin != null && !cin.equals(donor.getCin())) {
            if (donor.getCin() != null) throw new ConflictException("CIN cannot be changed");
            if (donors.existsByCinAndIdNot(cin, id) || (staff != null && staff.existsByCin(cin))) throw new ConflictException("CIN already used");
            donor.setCin(cin);
        }
        if (req.birthDate() != null) donor.setBirthDate(req.birthDate());
        return DonorResponse.from(donors.save(donor));
    }

    @Transactional
    public void delete(Long id) {
        Donor donor = find(id);
        donors.delete(donor);
    }

    private static String blankToNull(String s) { return s == null || s.isBlank() ? null : s.strip(); }

    /** Utilisé aussi par AppointmentService. */
    Donor find(Long id) {
        return donors.findById(id)
                .orElseThrow(() -> new NotFoundException("Donor " + id + " not found"));
    }
}