package tn.bloodlink.stock.projection;

import io.grpc.*;
import io.grpc.stub.StreamObserver;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Set;
import net.devh.boot.grpc.server.service.GrpcService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import tn.bloodlink.stock.projection.grpc.*;

@GrpcService(interceptors = BankStockProjectionEndpoint.Authorization.class)
public class BankStockProjectionEndpoint extends BankStockProjectionGrpc.BankStockProjectionImplBase {
    private static final Set<String> TYPES = Set.of("A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-");
    private final BankStockSnapshots rows;
    private final TransactionTemplate tx;

    public BankStockProjectionEndpoint(BankStockSnapshots rows, TransactionTemplate tx) { this.rows = rows; this.tx = tx; }

    @Override public void putSnapshot(BankSnapshot in, StreamObserver<SnapshotAccepted> observer) {
        if (!in.getBankCode().matches("[A-Za-z0-9_-]{1,20}") || !TYPES.contains(in.getBloodType())
                || in.getUnits() < 0 || in.getThreshold() < 0 || in.getRevision() < 1) {
            observer.onError(Status.INVALID_ARGUMENT.asRuntimeException());
            return;
        }
        Long revision = tx.execute(status -> {
            String id = in.getBankCode() + ":" + in.getBloodType();
            BankStockSnapshot row = rows.findLockedById(id).orElseGet(() -> new BankStockSnapshot(in.getBankCode(), in.getBloodType()));
            long result = row.apply(in.getRevision(), in.getUnits(), in.getThreshold());
            rows.save(row);
            return result;
        });
        observer.onNext(SnapshotAccepted.newBuilder().setAppliedRevision(revision).build());
        observer.onCompleted();
    }

    @Component
    static class Authorization implements ServerInterceptor {
        private static final Metadata.Key<String> HEADER = Metadata.Key.of("x-bloodlink-projection-key", Metadata.ASCII_STRING_MARSHALLER);
        private final String expected;
        Authorization(@Value("${bloodlink.projection.key:}") String expected) { this.expected = expected; }
        @Override public <Req, Res> ServerCall.Listener<Req> interceptCall(ServerCall<Req, Res> call, Metadata headers, ServerCallHandler<Req, Res> next) {
            String received = headers.get(HEADER);
            if (expected.length() < 32 || received == null || !MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), received.getBytes(StandardCharsets.UTF_8))) {
                call.close(Status.PERMISSION_DENIED, new Metadata());
                return new ServerCall.Listener<>() { };
            }
            return next.startCall(call, headers);
        }
    }
}
