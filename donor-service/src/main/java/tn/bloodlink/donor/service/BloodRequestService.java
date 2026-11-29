
package tn.bloodlink.donor.service;

import java.util.Optional;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.client.grpc.StockClient;
import tn.bloodlink.donor.client.grpc.StockInfo;
import tn.bloodlink.donor.client.soap.HospitalClient;
import tn.bloodlink.donor.client.soap.HospitalResult;
import tn.bloodlink.donor.domain.BloodRequest;
import tn.bloodlink.donor.dto.BloodRequestCreate;
import tn.bloodlink.donor.exception.ConflictException;
import tn.bloodlink.donor.repository.BloodRequestRepository;

@Service
public class BloodRequestService {

    private final BloodRequestRepository repository;
    private final StockClient stockClient;
    private final HospitalClient hospitalClient;

    public BloodRequestService(
            BloodRequestRepository repository,
            StockClient stockClient,
            HospitalClient hospitalClient) {
        this.repository = repository;
        this.stockClient = stockClient;
        this.hospitalClient = hospitalClient;
    }

    public BloodRequest create(BloodRequestCreate request) {

        boolean stockUnavailable = false;

        // 1. Check stock through gRPC
        Optional<StockInfo> stock;

        try {
            stock = stockClient.getStock(request.bloodType());
        } catch (RuntimeException exception) {
            stock = Optional.empty();
        }

        if (stock.isPresent()) {
            if (stock.get().units() < request.units()) {
                throw new ConflictException("Insufficient blood stock");
            }
        } else {
            stockUnavailable = true;
        }

        // 2. Send the request through SOAP
        HospitalResult hospitalResult;

        try {
            hospitalResult = hospitalClient.requestBloodUnits(
                    request.hospitalName(),
                    request.bloodType(),
                    request.units()
            );
        } catch (RuntimeException exception) {
            hospitalResult = new HospitalResult(
                    0L,
                    "PENDING",
                    "Hospital service is temporarily unavailable"
            );
        }

        // 3. Determine the final status
        String status = hospitalResult.status();

        if (stockUnavailable || "PENDING".equalsIgnoreCase(status)) {
            status = "PENDING_VERIFICATION";
        }

        // 4. Save the request
        BloodRequest bloodRequest = new BloodRequest(
                request.hospitalName(),
                request.bloodType(),
                request.units(),
                status
        );

        if (hospitalResult.requestId() > 0) {
            bloodRequest.setExternalRef(hospitalResult.requestId());
        }

        return repository.save(bloodRequest);
    }

    public BloodRequest findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Blood request not found"
                ));
    }
}
