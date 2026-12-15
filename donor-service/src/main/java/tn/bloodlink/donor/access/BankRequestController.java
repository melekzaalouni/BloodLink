package tn.bloodlink.donor.access;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;


/**
 * The hospital -> blood bank link (v6). A hospital sends a blood request to ONE chosen bank;
 * the bank answers: accept (the units are reserved in its own stock), refuse, then deliver.
 * Each request is also published to the nearby donors as an open request (table blood_requests,
 * status PENDING), which is closed (SATISFIED) when the bank delivers.
 * Roles: a hospital (or one of its doctors) creates and follows its requests; a bank (or one of
 * its managers) receives and answers them. Role check in AccessFilter.
 */
@RestController
@RequestMapping("/api/v1/bank-requests")
public class BankRequestController {
    public record Create(String bankCode, String bloodType, Integer units) { }
    public record View(Long id, String hospitalCode, String hospitalName, String hospitalCity,
            String bankCode, String bankName, String bankCity, String bloodType, int units, String status, Instant createdAt) { }

    private final BankRequestWorkflow workflow;

    public BankRequestController(BankRequestWorkflow workflow) { this.workflow = workflow; }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public View create(@RequestAttribute("access.claims") AccessToken.Claims who, @RequestBody Create input) {
        return workflow.create(who, input);
    }

    @GetMapping
    public List<View> list(@RequestAttribute("access.claims") AccessToken.Claims who) { return workflow.list(who); }

    @PostMapping("/{id}/accept")
    public ResponseEntity<?> accept(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable long id) {
        BankRequestWorkflow.Reservation result = workflow.accept(who, id);
        return result.request() != null ? ResponseEntity.ok(result.request()) : ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("message", "Not enough stock", "bloodType", result.bloodType(), "available", result.available()));
    }

    @PostMapping("/{id}/refuse")
    public View refuse(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable long id) { return workflow.refuse(who, id); }

    @PostMapping("/{id}/deliver")
    public View deliver(@RequestAttribute("access.claims") AccessToken.Claims who, @PathVariable long id) { return workflow.deliver(who, id); }
}
