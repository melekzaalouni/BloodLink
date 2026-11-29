
package tn.bloodlink.donor.controller;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import tn.bloodlink.donor.domain.BloodRequest;
import tn.bloodlink.donor.dto.BloodRequestCreate;
import tn.bloodlink.donor.service.BloodRequestService;

@RestController
@RequestMapping("/api/v1/blood-requests")
public class BloodRequestController {

    private final BloodRequestService bloodRequestService;

    public BloodRequestController(BloodRequestService bloodRequestService) {
        this.bloodRequestService = bloodRequestService;
    }

    @PostMapping
    public ResponseEntity<BloodRequest> create(
            @Valid @RequestBody BloodRequestCreate request) {

        BloodRequest saved = bloodRequestService.create(request);

        HttpStatus httpStatus =
                "PENDING_VERIFICATION".equals(saved.getStatus())
                        ? HttpStatus.ACCEPTED
                        : HttpStatus.CREATED;

        return ResponseEntity.status(httpStatus).body(saved);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BloodRequest> findById(@PathVariable Long id) {
        return ResponseEntity.ok(bloodRequestService.findById(id));
    }
}