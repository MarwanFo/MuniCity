package ma.municity.payment.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import ma.municity.payment.soap.HouseholdSituation;
import ma.municity.payment.soap.NationalRegistrySoapClient;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Passerelle résiliente vers le Registre national SOAP :
 * - Retry borné (2 tentatives)
 * - Circuit breaker Resilience4j ("nationalRegistry")
 * - Retourne Optional.empty() en fallback pour basculer vers EN_ATTENTE_REGISTRE_NATIONAL.
 */
@Service
public class RegistryGateway {

    private final NationalRegistrySoapClient soapClient;

    public RegistryGateway(NationalRegistrySoapClient soapClient) {
        this.soapClient = soapClient;
    }

    @CircuitBreaker(name = "nationalRegistry", fallbackMethod = "fallbackSituation")
    @Retry(name = "nationalRegistry")
    public Optional<HouseholdSituation> fetchSituation(String householdId) {
        return Optional.ofNullable(soapClient.fetchHouseholdSituation(householdId));
    }

    @SuppressWarnings("unused")
    private Optional<HouseholdSituation> fallbackSituation(String householdId, Throwable ex) {
        return Optional.empty();
    }
}

