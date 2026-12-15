package tn.bloodlink.donor.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import tn.bloodlink.donor.access.AccessToken;
import tn.bloodlink.donor.access.DonorAuthorization;
import tn.bloodlink.donor.dto.AppointmentRequest;
import tn.bloodlink.donor.dto.AppointmentResponse;
import tn.bloodlink.donor.service.AppointmentService;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/v1/donors/{donorId}/appointments")
@Tag(name = "Appointments")
public class AppointmentController {

    private final AppointmentService service;

    private final DonorAuthorization access;

    public AppointmentController(AppointmentService service, DonorAuthorization access) {
        this.service = service;
        this.access = access;
    }

    @PostMapping
    @Operation(summary = "Book a donation appointment for a donor")
    @ApiResponse(responseCode = "201", description = "Appointment booked")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "404", description = "Donor not found")
    @ApiResponse(responseCode = "422", description = "Less than 56 days since the last donation (R3)")
    public ResponseEntity<AppointmentResponse> book(@PathVariable Long donorId,
            @Valid @RequestBody AppointmentRequest request,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwner(who, donorId);
        AppointmentResponse created = service.book(donorId, request);
        // Pas d'endpoint GET /{id} dans le contrat : Location pointe vers la collection
        // du donneur
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List a donor's appointments")
    @ApiResponse(responseCode = "200", description = "List of appointments")
    @ApiResponse(responseCode = "404", description = "Donor not found")
    public List<AppointmentResponse> list(@PathVariable Long donorId,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwner(who, donorId);
        return service.list(donorId);
    }

    @PutMapping("/{appointmentId}")
    @Operation(summary = "Move an appointment to another slot (v7)")
    @ApiResponse(responseCode = "200", description = "Appointment moved")
    @ApiResponse(responseCode = "400", description = "Validation failed")
    @ApiResponse(responseCode = "404", description = "Donor or appointment not found")
    @ApiResponse(responseCode = "409", description = "Slot already booked")
    @ApiResponse(responseCode = "422", description = "Cancelled appointment, 56-day rule, or stock sufficient at this bank")
    public AppointmentResponse reschedule(@PathVariable Long donorId, @PathVariable Long appointmentId,
            @Valid @RequestBody AppointmentRequest request,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwner(who, donorId);
        return service.reschedule(donorId, appointmentId, request);
    }

    @PostMapping("/{appointmentId}/cancel")
    @Operation(summary = "Cancel an appointment (v7): the slot becomes free again")
    @ApiResponse(responseCode = "200", description = "Appointment cancelled")
    @ApiResponse(responseCode = "404", description = "Donor or appointment not found")
    public AppointmentResponse cancel(@PathVariable Long donorId, @PathVariable Long appointmentId,
            @RequestAttribute(name = "access.claims", required = false) AccessToken.Claims who) {
        access.requireOwner(who, donorId);
        return service.cancel(donorId, appointmentId);
    }
}
