package tn.bloodlink.donor.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import tn.bloodlink.donor.access.AccessToken;
import tn.bloodlink.donor.access.DonorAuthorization;
import tn.bloodlink.donor.access.DonorRegistration;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.bloodlink.donor.dto.DonorRequest;
import tn.bloodlink.donor.dto.DonorResponse;
import tn.bloodlink.donor.service.DonorService;

import java.net.URI;

@RestController
@RequestMapping("/api/v1/donors")
@Tag(name = "Donors")
public class DonorController {

    private final DonorService service;
    private final DonorAuthorization access;
    private final DonorRegistration registration;

    public DonorController(DonorService service, DonorAuthorization access, DonorRegistration registration) {
        this.service = service;
        this.access = access;
        this.registration = registration;
    }

    public record SignupRequest(@NotBlank @Size(max = 100) String fullName,
            @NotBlank @Email @Size(max = 254) String email,
            @Pattern(regexp = "^\\+?[0-9]{8,15}$") String phone,
            @NotBlank @Pattern(regexp = "^(A|B|AB|O)[+-]$") String bloodType,
            @PastOrPresent LocalDate lastDonation,
            @Pattern(regexp = "^[0-9]{8}$") String cin,
            @Past LocalDate birthDate,
            @NotBlank @Size(max = 50) String city,
            @NotBlank @Size(min = 8, max = 72) String password) { }

    @PostMapping
    @Operation(summary = "Register a donor and their login together")
    public ResponseEntity<DonorRegistration.Registered> create(@Valid @RequestBody SignupRequest request) {
        DonorRequest donor = new DonorRequest(request.fullName(), request.email(), request.phone(),
                request.bloodType(), request.lastDonation(), request.cin(), request.birthDate());
        DonorRegistration.Registered created = registration.register(donor, request.city(), request.password());
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a donor by ID (owner or administrator)")
    @ApiResponse(responseCode = "200", description = "Donor found")
    @ApiResponse(responseCode = "404", description = "Donor not found")
    public DonorResponse get(@PathVariable Long id,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwnerOrAdmin(who, id);
        return service.get(id);
    }

    @GetMapping
    @Operation(summary = "List donors (administrator)")
    @ApiResponse(responseCode = "200", description = "Page of donors")
    public Page<DonorResponse> list(@PageableDefault(size = 20) Pageable pageable,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireAdmin(who);
        return service.list(pageable);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update your donor record")
    @ApiResponse(responseCode = "200", description = "Donor updated")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "404", description = "Donor not found")
    @ApiResponse(responseCode = "409", description = "Donor data conflicts with an existing record")
    public DonorResponse update(@PathVariable Long id, @Valid @RequestBody DonorRequest request,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwner(who, id);
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a donor (administrator)")
    @ApiResponse(responseCode = "204", description = "Donor deleted")
    @ApiResponse(responseCode = "404", description = "Donor not found")
    public void delete(@PathVariable Long id,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireAdmin(who);
        service.delete(id);
    }
}