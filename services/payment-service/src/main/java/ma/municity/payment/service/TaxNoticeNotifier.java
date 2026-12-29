package ma.municity.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import ma.municity.payment.model.PaymentOutboxEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Component
public class TaxNoticeNotifier implements TaxPaidNotifier {
    private final RestClient client;
    private final ObjectMapper mapper;

    public TaxNoticeNotifier(ObjectMapper mapper,
            @Value("${municity.services.tax-url:http://tax-service:8091}") String taxUrl) {
        this.mapper = mapper;
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(3000);
        client = RestClient.builder().baseUrl(taxUrl).requestFactory(factory)
                .defaultHeader("X-Auth-Sub", "payment-service")
                .defaultHeader("X-Auth-Roles", "SERVICE_INTERNE").build();
    }

    @Override
    public void publish(PaymentOutboxEvent event) {
        UUID noticeId;
        try {
            noticeId = UUID.fromString(mapper.readTree(event.getPayloadJson()).required("noticeId").asString());
        } catch (JacksonException ex) {
            throw new IllegalArgumentException("Événement TaxPaid invalide", ex);
        }
        // The tax service accepts a replay if a previous response was lost.
        JsonNode result = client.post().uri("/api/v1/taxes/notices/{id}/pay", noticeId)
                .retrieve().body(JsonNode.class);
        if (result == null || !noticeId.toString().equals(result.path("id").asString())
                || !"PAID".equals(result.path("status").asString())) {
            throw new IllegalStateException("Règlement fiscal non confirmé");
        }
    }
}
