package tn.bloodlink.donor.client;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import net.devh.boot.grpc.client.inject.GrpcClient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tn.bloodlink.stock.grpc.GetStockRequest;
import tn.bloodlink.stock.grpc.StockLevel;
import tn.bloodlink.stock.grpc.StockServiceGrpc;
import tn.bloodlink.stock.grpc.StreamStockRequest;
import tn.bloodlink.stock.grpc.UpdateStockRequest;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Client gRPC de stock-service.
 * Règle : une réponse métier (NOT_FOUND) est une valeur de retour ;
 * une panne réseau (UNAVAILABLE, DEADLINE_EXCEEDED) est une exception,
 * rattrapée par Resilience4j qui appelle la méthode de repli.
 */
@Component
public class StockClient {

    private static final Logger log = LoggerFactory.getLogger(StockClient.class);

    @GrpcClient("stock")
    private StockServiceGrpc.StockServiceBlockingStub stub;

    @Value("${bloodlink.stock.deadline-ms:2000}")
    private long deadlineMs;

    // Appel unaire. Retry autorisé : une lecture ne crée aucune donnée.
    @Retry(name = "stock")
    @CircuitBreaker(name = "stock", fallbackMethod = "getStockFallback")
    public StockInfo getStock(String bloodType) {
        try {
            StockLevel l = stub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                    .getStock(GetStockRequest.newBuilder().setBloodType(bloodType).build());
            return new StockInfo(l.getBloodType(), l.getUnits(), l.getUrgent(), true, false);
        } catch (StatusRuntimeException e) {
            if (e.getStatus().getCode() == Status.Code.NOT_FOUND) {
                return StockInfo.notFound(bloodType);      // réponse métier, pas une panne
            }
            throw e;                                       // UNAVAILABLE, DEADLINE_EXCEEDED...
        }
    }

    public StockInfo getStockFallback(String bloodType, Throwable t) {
        log.warn("stock-service indisponible ({}), réponse de repli", t.toString());
        return StockInfo.unknown(bloodType);
    }

    // Server streaming : on lit un tour complet (8 groupes) et on garde les groupes urgents.
    @CircuitBreaker(name = "stock", fallbackMethod = "urgentFallback")
    public List<StockInfo> urgentLevels() {
        Iterator<StockLevel> it = stub.withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .streamStockLevels(StreamStockRequest.newBuilder()
                        .setIntervalSeconds(1).setMaxUpdates(1).build());
        List<StockInfo> result = new ArrayList<>();
        while (it.hasNext()) {
            StockLevel l = it.next();
            if (l.getUrgent()) {
                result.add(new StockInfo(l.getBloodType(), l.getUnits(), true, true, false));
            }
        }
        return result;
    }

    public List<StockInfo> urgentFallback(Throwable t) {
        log.warn("stock-service indisponible pour les besoins urgents : {}", t.toString());
        return List.of();                                  // liste vide plutôt qu'une erreur
    }
    public StockInfo updateStock(String bloodType, int delta) {

        StockLevel level = stub
                .withDeadlineAfter(deadlineMs, TimeUnit.MILLISECONDS)
                .updateStock(
                        UpdateStockRequest.newBuilder()
                                .setBloodType(bloodType)
                                .setDelta(delta)
                                .build()
                );

        return new StockInfo(
                level.getBloodType(),
                level.getUnits(),
                level.getUrgent(),
                true,
                false
        );
    }
}
