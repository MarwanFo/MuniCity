package ma.municity.payment.service;

import tools.jackson.databind.JsonNode;
import ma.municity.payment.model.FeeAssessment;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;
import ma.municity.payment.repository.FeeAssessmentRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;
import java.util.Optional;

/**
 * Contrôle le montant dû côté serveur via :
 * 1) les dossiers déjà calculés localement (fee_assessment), sinon
 * 2) l'API propriétaire de tax-service (/api/v1/taxes/notices?citizenId=...).
 */
@Component
public class OwnerApiDueAmountClient implements DueAmountClient {

    private final FeeAssessmentRepository assessmentRepository;
    private final RestClient restClient;
    private final String taxServiceUrl;

    public OwnerApiDueAmountClient(
            FeeAssessmentRepository assessmentRepository,
            @Value("${municity.services.tax-url:http://tax-service:8091}") String taxServiceUrl) {
        this.assessmentRepository = assessmentRepository;
        this.taxServiceUrl = taxServiceUrl;
        this.restClient = RestClient.create();
    }

    @Override
    public Optional<Due> resolve(String referenceId, String citizenId) {
        Optional<FeeAssessment> local = assessmentRepository.findByReferenceId(referenceId);
        if (local.isPresent()) {
            FeeAssessment fa = local.get();
            if (!fa.getCitizenId().equals(citizenId)) {
                throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Cette référence n'appartient pas à ce contribuable.");
            }
            if (fa.getStatus() == AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL) {
                throw new PaymentServiceException(HttpStatus.CONFLICT, "PENDING_REGISTRY",
                        "Exonération en attente du Registre national.");
            }
            return Optional.of(new Due(referenceId, fa.getNetAmountMad(), null));
        }

        try {
            JsonNode notices = restClient.get()
                    .uri(taxServiceUrl + "/api/v1/taxes/notices?citizenId={cit}", citizenId)
                    .header("X-Auth-Sub", "payment-service")
                    .header("X-Auth-Roles", "SERVICE_INTERNE")
                    .retrieve()
                    .body(JsonNode.class);
            if (notices != null && notices.isArray()) {
                for (JsonNode n : notices) {
                    if (referenceId.equals(n.path("reference").asString())
                            || referenceId.equals(n.path("id").asString())) {
                        if (!citizenId.equals(n.path("citizenId").asString())) {
                            return Optional.empty();
                        }
                        String status = n.path("status").asString();
                        if (!"TO_PAY".equals(status) && !"OVERDUE".equals(status)) {
                            throw new PaymentServiceException(HttpStatus.CONFLICT, "NOTICE_NOT_PAYABLE",
                                    "Cet avis ne peut plus être réglé.");
                        }
                        return Optional.of(new Due(n.required("reference").asString(),
                                n.required("totalAmountMad").decimalValue(), UUID.fromString(n.required("id").asString())));
                    }
                }
            }
            return Optional.empty();
        } catch (PaymentServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new PaymentServiceException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE",
                    "Service propriétaire indisponible pour vérifier le montant dû.");
        }
    }
}

