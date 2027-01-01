package ma.municity.registry;

import jakarta.jws.WebService;
import ma.municity.registry.model.HouseholdSituation;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Simulateur SOAP « Registre national » (données fictives pour F-23 / RM-03).
 */
@WebService(
        serviceName = "NationalRegistryService",
        portName = "NationalRegistryPort",
        targetNamespace = "http://registry.municity.ma/",
        endpointInterface = "ma.municity.registry.NationalRegistryService"
)
public class NationalRegistryEndpoint implements NationalRegistryService {

    private final long simulatedDelayMs;

    private static final Map<String, HouseholdSituation> DEMO_HOUSEHOLDS = Map.of(
            "foy-42", new HouseholdSituation(true, "foy-42", "SOCIAL_AID", new BigDecimal("18000.00"), 3, true),
            "foy-10", new HouseholdSituation(true, "foy-10", "LOW_INCOME", new BigDecimal("26000.00"), 2, true),
            "foy-dis", new HouseholdSituation(true, "foy-dis", "DISABILITY", new BigDecimal("30000.00"), 1, true),
            "foy-std", new HouseholdSituation(true, "foy-std", "STANDARD", new BigDecimal("95000.00"), 1, false)
    );

    public NationalRegistryEndpoint() {
        this(2500L);
    }

    public NationalRegistryEndpoint(long simulatedDelayMs) {
        this.simulatedDelayMs = simulatedDelayMs;
    }

    @Override
    public HouseholdSituation getHouseholdSituation(String householdId) {
        if ("foy-slow".equals(householdId)) {
            try {
                Thread.sleep(simulatedDelayMs);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            return new HouseholdSituation(true, "foy-slow", "STANDARD", new BigDecimal("50000.00"), 0, false);
        }
        if (householdId == null || householdId.isBlank()) {
            return new HouseholdSituation(false, "", "UNKNOWN", BigDecimal.ZERO, 0, false);
        }
        HouseholdSituation found = DEMO_HOUSEHOLDS.get(householdId.trim());
        if (found != null) {
            return found;
        }
        return new HouseholdSituation(false, householdId.trim(), "UNKNOWN", BigDecimal.ZERO, 0, false);
    }
}

