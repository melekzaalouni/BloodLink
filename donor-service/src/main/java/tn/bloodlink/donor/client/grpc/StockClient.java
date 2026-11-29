
package tn.bloodlink.donor.client.grpc;

import io.grpc.Status;
import io.grpc.StatusRuntimeException;

import net.devh.boot.grpc.client.inject.GrpcClient;

import org.springframework.stereotype.Component;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;

import tn.bloodlink.stock.grpc.GetStockRequest;
import tn.bloodlink.stock.grpc.StockLevel;
import tn.bloodlink.stock.grpc.StockServiceGrpc;
import tn.bloodlink.stock.grpc.StreamStockRequest;
import tn.bloodlink.stock.grpc.UpdateStockRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

@Component
public class StockClient {

    @GrpcClient("stock-service")
    private StockServiceGrpc.StockServiceBlockingStub stockStub;

    // 1. Get stock information
    @Retry(name = "stockService")
    @CircuitBreaker(
            name = "stockService",
            fallbackMethod = "getStockFallback"
    )
    public Optional<StockInfo> getStock(String bloodType) {

        GetStockRequest request = GetStockRequest.newBuilder()
                .setBloodType(bloodType)
                .build();

        try {
            StockLevel response = stockStub
                    .withDeadlineAfter(2, TimeUnit.SECONDS)
                    .getStock(request);

            return Optional.of(toStockInfo(response));

        } catch (StatusRuntimeException exception) {

            if (Status.fromThrowable(exception).getCode()
                    == Status.Code.NOT_FOUND) {
                return Optional.empty();
            }

            throw exception;
        }
    }

    // 2. Update stock
    @Retry(name = "stockService")
    @CircuitBreaker(
            name = "stockService",
            fallbackMethod = "updateStockFallback"
    )
    public StockInfo updateStock(String bloodType, int delta) {

        UpdateStockRequest request = UpdateStockRequest.newBuilder()
                .setBloodType(bloodType)
                .setDelta(delta)
                .build();

        StockLevel response = stockStub
                .withDeadlineAfter(2, TimeUnit.SECONDS)
                .updateStock(request);

        return toStockInfo(response);
    }

    // 3. Receive stock levels using server streaming
    @Retry(name = "stockService")
    @CircuitBreaker(
            name = "stockService",
            fallbackMethod = "streamStockLevelsFallback"
    )
    public List<StockInfo> streamStockLevels(
            int intervalSeconds,
            int maxUpdates) {

        if (intervalSeconds <= 0 || maxUpdates <= 0) {
            throw new IllegalArgumentException(
                    "intervalSeconds and maxUpdates must be positive"
            );
        }

        StreamStockRequest request = StreamStockRequest.newBuilder()
                .setIntervalSeconds(intervalSeconds)
                .setMaxUpdates(maxUpdates)
                .build();

        List<StockInfo> stockLevels = new ArrayList<>();

        stockStub
                .withDeadlineAfter(
                        (long) intervalSeconds * maxUpdates + 5,
                        TimeUnit.SECONDS
                )
                .streamStockLevels(request)
                .forEachRemaining(response ->
                        stockLevels.add(toStockInfo(response))
                );

        return stockLevels;
    }

    // 4. Fallback for getStock
    private Optional<StockInfo> getStockFallback(
            String bloodType,
            Throwable exception) {

        throw new IllegalStateException(
                "Stock service is temporarily unavailable",
                exception
        );
    }

    // 5. Fallback for updateStock
    private StockInfo updateStockFallback(
            String bloodType,
            int delta,
            Throwable exception) {

        throw new IllegalStateException(
                "Cannot update stock: stock service is unavailable",
                exception
        );
    }

    // 6. Fallback for streaming
    private List<StockInfo> streamStockLevelsFallback(
            int intervalSeconds,
            int maxUpdates,
            Throwable exception) {

        throw new IllegalStateException(
                "Cannot retrieve stock levels: stock service is unavailable",
                exception
        );
    }

    // Convert generated gRPC response into our StockInfo DTO
    private StockInfo toStockInfo(StockLevel response) {

        return new StockInfo(
                response.getBloodType(),
                response.getUnits(),
                response.getThreshold(),
                response.getUrgent(),
                response.getUpdatedAtEpoch()
        );
    }
}
