package ma.municity.payment.service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

public interface DueAmountClient {
    record Due(String reference, BigDecimal amountMad, UUID noticeId) {}

    Optional<Due> resolve(String referenceId, String citizenId);
}

