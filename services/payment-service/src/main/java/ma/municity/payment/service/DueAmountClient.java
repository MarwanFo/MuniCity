package ma.municity.payment.service;

import java.math.BigDecimal;
import java.util.Optional;

public interface DueAmountClient {
    Optional<BigDecimal> resolveAmountDueMad(String referenceId, String citizenId);
}

