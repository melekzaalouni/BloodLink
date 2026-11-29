package tn.bloodlink.donor.dto;

import tn.bloodlink.donor.client.grpc.StockInfo;
import tn.bloodlink.donor.client.soap.HospitalResult;
import tn.bloodlink.donor.domain.BloodRequest;

public record BloodRequestResponse(
        Long id,
        String hospitalName,
        String bloodType,
        int units,
        String status,
        Boolean stockKnown,
        boolean degraded
) {
    public static BloodRequestResponse of(
            BloodRequest entity,
            StockInfo stockInfo,
            HospitalResult hospitalResult) {

        boolean isDegraded =
                stockInfo.degraded() || hospitalResult.degraded();

        return new BloodRequestResponse(
                entity.getId(),
                entity.getHospitalName(),
                entity.getBloodType(),
                entity.getUnits(),
                entity.getStatus(),
                stockInfo.found(),
                isDegraded
        );
    }
}