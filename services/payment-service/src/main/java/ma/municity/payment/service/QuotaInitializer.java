package ma.municity.payment.service;

import ma.municity.payment.model.HouseholdExemptionQuota;
import ma.municity.payment.model.HouseholdQuotaId;
import ma.municity.payment.repository.HouseholdExemptionQuotaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Service
public class QuotaInitializer {

    private final HouseholdExemptionQuotaRepository quotaRepository;

    public QuotaInitializer(HouseholdExemptionQuotaRepository quotaRepository) {
        this.quotaRepository = quotaRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void ensureExists(HouseholdQuotaId quotaId, BigDecimal annualCapMad) {
        if (!quotaRepository.existsById(quotaId)) {
            quotaRepository.saveAndFlush(new HouseholdExemptionQuota(quotaId, annualCapMad));
        }
    }
}

