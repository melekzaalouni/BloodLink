package tn.bloodlink.donor.integration;

import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "bloodlink.projection.enabled", havingValue = "true")
public class ProjectionDelivery {
    private static final Logger LOG = LoggerFactory.getLogger(ProjectionDelivery.class);
    private final ProjectionEvents events;
    private final ProjectionClients clients;
    private final TransactionTemplate tx;
    private final int maxDelaySeconds;

    public ProjectionDelivery(ProjectionEvents events, ProjectionClients clients, TransactionTemplate tx,
            @Value("${bloodlink.projection.retry-max-seconds:300}") int maxDelaySeconds) {
        if (maxDelaySeconds < 1 || maxDelaySeconds > 3600) throw new IllegalArgumentException("Invalid projection retry limit");
        this.events = events; this.clients = clients; this.tx = tx; this.maxDelaySeconds = maxDelaySeconds;
    }

    @Scheduled(fixedDelayString = "${bloodlink.projection.delay-ms:2000}")
    public void deliverAvailable() {
        for (ProjectionEvent snapshot : events.findTop8ByNextAttemptLessThanEqualOrderById(Instant.now())) {
            try {
                long confirmed = clients.publish(snapshot);
                if (confirmed < snapshot.getId()) throw new IllegalStateException("Incomplete projection acknowledgment");
                // Another worker may have finished an identical delivery. Destination updates are idempotent.
                tx.executeWithoutResult(status -> events.findById(snapshot.getId()).ifPresent(events::delete));
            } catch (RuntimeException e) {
                LOG.warn("Projection {} not acknowledged; will retry ({})", snapshot.getKind(), e.getClass().getSimpleName());
                tx.executeWithoutResult(status -> events.findById(snapshot.getId()).ifPresent(event -> event.retry(Instant.now(), maxDelaySeconds)));
            }
        }
    }

    @Configuration(proxyBeanMethods = false)
    @EnableScheduling
    @ConditionalOnProperty(name = "bloodlink.projection.enabled", havingValue = "true")
    static class WorkerConfiguration { }
}
