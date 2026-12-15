package tn.bloodlink.donor.integration;

import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Metadata;
import io.grpc.stub.MetadataUtils;
import jakarta.annotation.PreDestroy;
import java.net.URI;
import java.util.concurrent.TimeUnit;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.dom.DOMResult;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.ws.client.core.WebServiceTemplate;
import org.springframework.ws.transport.context.TransportContextHolder;
import org.springframework.ws.transport.http.HttpUrlConnection;
import org.springframework.ws.transport.http.HttpUrlConnectionMessageSender;
import org.w3c.dom.Element;
import tn.bloodlink.stock.projection.grpc.*;

@Component
@ConditionalOnProperty(name = "bloodlink.projection.enabled", havingValue = "true")
public class ProjectionClients {
    private static final String SOAP_NS = "http://bloodlink.tn/hospital";
    private static final String KEY_HEADER = "x-bloodlink-projection-key";
    private final ManagedChannel stock;
    private final BankStockProjectionGrpc.BankStockProjectionBlockingStub grpc;
    private final WebServiceTemplate soap = new WebServiceTemplate();
    private final String key;
    private final URI hospital;

    public ProjectionClients(@Value("${bloodlink.projection.stock-target:}") String stockTarget,
            @Value("${bloodlink.projection.hospital-url:}") URI hospital,
            @Value("${bloodlink.projection.key:}") String key,
            @Value("${bloodlink.projection.private-network-plaintext:false}") boolean allowPlaintext) {
        if (!key.matches("[A-Za-z0-9_-]{32,128}") || !stockTarget.matches("[A-Za-z0-9.-]+:[0-9]{1,5}")
                || hospital.getHost() == null || hospital.getRawUserInfo() != null || hospital.getRawFragment() != null
                || !("https".equals(hospital.getScheme()) || (allowPlaintext && "http".equals(hospital.getScheme())))) {
            throw new IllegalArgumentException("Projection requires a shared key and explicit internal service addresses");
        }
        this.key = key;
        this.hospital = hospital;
        var channel = ManagedChannelBuilder.forTarget(stockTarget).disableRetry();
        stock = (allowPlaintext ? channel.usePlaintext() : channel.useTransportSecurity()).build();
        Metadata metadata = new Metadata();
        metadata.put(Metadata.Key.of(KEY_HEADER, Metadata.ASCII_STRING_MARSHALLER), key);
        grpc = BankStockProjectionGrpc.newBlockingStub(stock).withInterceptors(MetadataUtils.newAttachHeadersInterceptor(metadata));
        var sender = new HttpUrlConnectionMessageSender() {
            @Override protected void prepareConnection(java.net.HttpURLConnection connection) throws java.io.IOException {
                super.prepareConnection(connection);
                connection.setInstanceFollowRedirects(false);
            }
        };
        sender.setConnectionTimeout(java.time.Duration.ofSeconds(2));
        sender.setReadTimeout(java.time.Duration.ofSeconds(3));
        soap.setMessageSender(sender);
    }

    long publish(ProjectionEvent event) {
        if (event.getKind() == ProjectionEvent.Kind.STOCK) {
            return grpc.withDeadlineAfter(3, TimeUnit.SECONDS).putSnapshot(BankSnapshot.newBuilder()
                    .setBankCode(event.getBankCode()).setBloodType(event.getBloodType())
                    .setUnits(event.getUnits()).setThreshold(event.getThreshold()).setRevision(event.getId()).build()).getAppliedRevision();
        }
        return workflow(event);
    }

    private long workflow(ProjectionEvent event) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            var document = factory.newDocumentBuilder().newDocument();
            Element root = document.createElementNS(SOAP_NS, "h:PutWorkflowSnapshotRequest");
            document.appendChild(root);
            append(root, "requestId", event.getRequestId()); append(root, "hospitalCode", event.getHospitalCode());
            append(root, "bankCode", event.getBankCode()); append(root, "bloodType", event.getBloodType());
            append(root, "units", event.getUnits()); append(root, "state", event.getState()); append(root, "revision", event.getId());
            DOMResult reply = new DOMResult();
            boolean read = soap.sendSourceAndReceiveToResult(hospital.toString(), new javax.xml.transform.dom.DOMSource(document), ignored -> {
                var context = TransportContextHolder.getTransportContext();
                if (context == null || !(context.getConnection() instanceof HttpUrlConnection connection)) throw new IllegalStateException("Unsupported SOAP transport");
                connection.addRequestHeader(KEY_HEADER, key);
            }, reply);
            if (!read || !(reply.getNode() instanceof org.w3c.dom.Document response)) throw new IllegalStateException("Missing SOAP acknowledgment");
            Element acknowledgement = response.getDocumentElement();
            if (!SOAP_NS.equals(acknowledgement.getNamespaceURI()) || !"PutWorkflowSnapshotResponse".equals(acknowledgement.getLocalName())) {
                throw new IllegalStateException("Unexpected SOAP acknowledgment");
            }
            var values = acknowledgement.getElementsByTagNameNS(SOAP_NS, "appliedRevision");
            if (values.getLength() != 1) throw new IllegalStateException("Missing applied revision");
            return Long.parseLong(values.item(0).getTextContent());
        } catch (javax.xml.parsers.ParserConfigurationException e) {
            throw new IllegalStateException("SOAP configuration invalid", e);
        }
    }

    private static void append(Element parent, String name, Object value) {
        Element child = parent.getOwnerDocument().createElementNS(SOAP_NS, "h:" + name);
        child.setTextContent(String.valueOf(value));
        parent.appendChild(child);
    }
    @PreDestroy void close() { stock.shutdownNow(); }
}
