
package tn.bloodlink.donor.client.soap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.soap.client.SoapFaultClientException;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

import tn.bloodlink.donor.soap.CheckRequestStatusRequest;
import tn.bloodlink.donor.soap.CheckRequestStatusResponse;
import tn.bloodlink.donor.soap.RequestBloodUnitsRequest;
import tn.bloodlink.donor.soap.RequestBloodUnitsResponse;

@Component
public class HospitalClient {

    private final WebServiceTemplate webServiceTemplate;
    private final String hospitalUrl;

    public HospitalClient(
            WebServiceTemplate hospitalWebServiceTemplate,
            @Value("${hospital.service.url}") String hospitalUrl) {
        this.webServiceTemplate = hospitalWebServiceTemplate;
        this.hospitalUrl = hospitalUrl;
    }

    // 1. Send a blood request to the hospital
    @Retry(name = "hospitalService")
    @CircuitBreaker(
            name = "hospitalService",
            fallbackMethod = "requestBloodUnitsFallback"
    )
    public HospitalResult requestBloodUnits(
            String hospitalName,
            String bloodType,
            int units) {

        RequestBloodUnitsRequest request =
                new RequestBloodUnitsRequest();

        request.setHospitalName(hospitalName);
        request.setBloodType(bloodType);
        request.setUnits(units);

        try {
            RequestBloodUnitsResponse response =
                    (RequestBloodUnitsResponse) webServiceTemplate
                            .marshalSendAndReceive(hospitalUrl, request);

            return new HospitalResult(
                    response.getRequestId(),
                    response.getStatus().value(),
                    response.getMessage()
            );

        } catch (SoapFaultClientException exception) {

            return new HospitalResult(
                    0L,
                    "REJECTED",
                    exception.getFaultStringOrReason()
            );
        }
    }

    // 2. Check the status of an existing request
    public HospitalStatusResult checkRequestStatus(long requestId) {

        CheckRequestStatusRequest request =
                new CheckRequestStatusRequest();

        request.setRequestId(requestId);

        CheckRequestStatusResponse response =
                (CheckRequestStatusResponse) webServiceTemplate
                        .marshalSendAndReceive(hospitalUrl, request);

        return new HospitalStatusResult(
                response.getRequestId(),
                response.getStatus().value(),
                response.getBloodType(),
                response.getUnits()
        );
    }

    // 3. Fallback when the hospital service is unavailable
    private HospitalResult requestBloodUnitsFallback(
            String hospitalName,
            String bloodType,
            int units,
            Throwable exception) {

        return new HospitalResult(
                0L,
                "PENDING",
                "Hospital service is temporarily unavailable"
        );
    }
}
