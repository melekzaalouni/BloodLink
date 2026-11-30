package tn.bloodlink.donor.controller;

import java.net.URI;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import tn.bloodlink.donor.domain.BloodRequest;
import tn.bloodlink.donor.dto.BloodRequestCreate;
import tn.bloodlink.donor.dto.BloodRequestResponse;
import tn.bloodlink.donor.service.BloodRequestService;

@RestController
@RequestMapping("/api/v1/blood-requests")
public class BloodRequestController {

    private final BloodRequestService bloodRequestService;

    public BloodRequestController(BloodRequestService bloodRequestService) {
        this.bloodRequestService = bloodRequestService;
    }

    @PostMapping
    public ResponseEntity<BloodRequestResponse> create(
            @Valid @RequestBody BloodRequestCreate request) {

        BloodRequestResponse saved = bloodRequestService.create(request);

        URI location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(saved.id())
                .toUri();

        HttpStatus httpStatus = saved.degraded()
                ? HttpStatus.ACCEPTED
                : HttpStatus.CREATED;

        return ResponseEntity.status(httpStatus)
                .location(location)
                .body(saved);
    }

    @GetMapping("/{id}")
    public ResponseEntity<BloodRequest> findById(@PathVariable Long id) {
        return ResponseEntity.ok(bloodRequestService.findById(id));
    }
}