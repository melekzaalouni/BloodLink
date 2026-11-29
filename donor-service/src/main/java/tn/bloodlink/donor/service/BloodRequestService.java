package tn.bloodlink.donor.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import tn.bloodlink.donor.client.grpc.StockClient;
import tn.bloodlink.donor.client.grpc.StockInfo;
import tn.bloodlink.donor.client.soap.HospitalClient;
import tn.bloodlink.donor.client.soap.HospitalResult;
import tn.bloodlink.donor.domain.BloodRequest;
import tn.bloodlink.donor.dto.BloodRequestCreate;
import tn.bloodlink.donor.dto.BloodRequestResponse;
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

    public BloodRequestResponse create(BloodRequestCreate request) {

        // 1. Check stock through gRPC
        StockInfo stock = stockClient.getStock(request.bloodType());

        if (stock.found() && stock.units() < request.units()) {
            throw new ConflictException("Insufficient blood stock");
        }

        // 2. Send the request through SOAP
        HospitalResult hospitalResult = hospitalClient.requestBloodUnits(
                request.hospitalName(),
                request.bloodType(),
                request.units()
        );

        // 3. Determine the final status
        String status = hospitalResult.status();

        if (stock.degraded() || hospitalResult.degraded()) {
            status = "PENDING_VERIFICATION";
        }

        // 4. Save the request in the donor database
        BloodRequest bloodRequest = new BloodRequest(
                request.hospitalName(),
                request.bloodType(),
                request.units(),
                status
        );

        if (hospitalResult.requestId() > 0) {
            bloodRequest.setExternalRef(hospitalResult.requestId());
        }

        BloodRequest saved = repository.save(bloodRequest);

        // 5. Return the response DTO
        return BloodRequestResponse.of(saved, stock, hospitalResult);
    }

    public BloodRequest findById(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Blood request not found"
                ));
    }
}