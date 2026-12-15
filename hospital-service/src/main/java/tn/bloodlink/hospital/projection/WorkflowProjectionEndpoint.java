package tn.bloodlink.hospital.projection;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.ws.server.endpoint.annotation.*;
import org.springframework.ws.soap.server.endpoint.annotation.SoapFault;
import org.springframework.ws.soap.server.endpoint.annotation.FaultCode;
import org.springframework.ws.transport.context.TransportContext;
import org.springframework.ws.transport.context.TransportContextHolder;
import org.springframework.ws.transport.http.HttpServletConnection;
import tn.bloodlink.hospital.ws.PutWorkflowSnapshotRequest;
import tn.bloodlink.hospital.ws.PutWorkflowSnapshotResponse;

@Endpoint
public class WorkflowProjectionEndpoint {
    private final WorkflowSnapshots rows;
    private final TransactionTemplate tx;
    private final String key;

    public WorkflowProjectionEndpoint(WorkflowSnapshots rows, TransactionTemplate tx, @Value("${bloodlink.projection.key:}") String key) {
        this.rows = rows; this.tx = tx; this.key = key;
    }

    @PayloadRoot(namespace = "http://bloodlink.tn/hospital", localPart = "PutWorkflowSnapshotRequest")
    @ResponsePayload public PutWorkflowSnapshotResponse put(@RequestPayload PutWorkflowSnapshotRequest request) {
        TransportContext context = TransportContextHolder.getTransportContext();
        String supplied = context != null && context.getConnection() instanceof HttpServletConnection connection
                ? connection.getHttpServletRequest().getHeader("X-BloodLink-Projection-Key") : null;
        if (key.length() < 32 || supplied == null || !MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            throw new Rejected("Projection access denied");
        }
        try {
            long id = request.getRequestId().longValueExact();
            long version = request.getRevision().longValueExact();
            if (id < 1 || version < 1 || !isCode(request.getBankCode()) || !isCode(request.getHospitalCode())
                    || request.getUnits() < 1 || request.getUnits() > 50
                    || !Set.of("SENT", "ACCEPTED", "REFUSED", "DELIVERED").contains(request.getState())) throw new Rejected("Invalid workflow snapshot");
            Long revision = tx.execute(status -> {
                WorkflowSnapshot row = rows.findLockedById(id).orElseGet(() -> new WorkflowSnapshot(id));
                long applied = row.apply(version, request.getHospitalCode(), request.getBankCode(), request.getBloodType(), request.getUnits(), request.getState());
                rows.save(row);
                return applied;
            });
            PutWorkflowSnapshotResponse response = new PutWorkflowSnapshotResponse();
            response.setAppliedRevision(BigInteger.valueOf(revision));
            return response;
        } catch (ArithmeticException e) { throw new Rejected("Invalid workflow number"); }
    }
    private static boolean isCode(String value) { return value != null && value.matches("[A-Za-z0-9_-]{1,20}"); }

    @SoapFault(faultCode = FaultCode.CLIENT)
    static class Rejected extends RuntimeException { Rejected(String reason) { super(reason); } }
}
