package ma.municity.payment.service;

import ma.municity.payment.dto.CalculateExemptionRequest;
import ma.municity.payment.dto.FeeAssessmentDto;
import ma.municity.payment.model.FeeAssessment;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;
import ma.municity.payment.model.HouseholdExemptionQuota;
import ma.municity.payment.model.HouseholdQuotaId;
import ma.municity.payment.repository.FeeAssessmentRepository;
import ma.municity.payment.repository.HouseholdExemptionQuotaRepository;
import ma.municity.payment.soap.HouseholdSituation;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ExemptionCalculationService {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    private final FeeAssessmentRepository assessmentRepository;
    private final HouseholdExemptionQuotaRepository quotaRepository;
    private final QuotaInitializer quotaInitializer;
    private final RegistryGateway registryGateway;
    private final BigDecimal annualHouseholdCapMad;
    private final int maxRecalcAttempts;

    public ExemptionCalculationService(
            FeeAssessmentRepository assessmentRepository,
            HouseholdExemptionQuotaRepository quotaRepository,
            QuotaInitializer quotaInitializer,
            RegistryGateway registryGateway,
            @Value("${municity.exemption.annual-household-cap-mad:1000.00}") BigDecimal annualHouseholdCapMad,
            @Value("${municity.exemption.max-recalculate-attempts:5}") int maxRecalcAttempts) {
        this.assessmentRepository = assessmentRepository;
        this.quotaRepository = quotaRepository;
        this.quotaInitializer = quotaInitializer;
        this.registryGateway = registryGateway;
        this.annualHouseholdCapMad = annualHouseholdCapMad.setScale(2, RoundingMode.HALF_UP);
        this.maxRecalcAttempts = maxRecalcAttempts;
    }

    /**
     * Calcule l'exonération RM-03 avec plafond annuel transactionnel par foyer.
     * En cas de panne SOAP, enregistre EN_ATTENTE_REGISTRE_NATIONAL sans consommer le plafond.
     */
    @Transactional
    public FeeAssessmentDto calculateOrDefer(CalculateExemptionRequest req) {
        Optional<FeeAssessment> existingOpt = assessmentRepository.findByReferenceId(req.referenceId());
        if (existingOpt.isPresent()) {
            FeeAssessment existing = existingOpt.get();
            if (existing.getStatus() != AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL) {
                return FeeAssessmentDto.from(existing);
            }
            return tryResolveDeferred(existing);
        }

        BigDecimal base = req.baseAmountMad().setScale(2, RoundingMode.HALF_UP);
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        Optional<HouseholdSituation> situationOpt = registryGateway.fetchSituation(req.householdId());

        if (situationOpt.isEmpty()) {
            FeeAssessment deferred = new FeeAssessment(
                    UUID.randomUUID(),
                    req.referenceId(),
                    req.citizenId(),
                    req.householdId(),
                    req.fiscalYear(),
                    base,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    base,
                    null,
                    AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL,
                    now
            );
            return FeeAssessmentDto.from(assessmentRepository.saveAndFlush(deferred));
        }

        HouseholdSituation situation = situationOpt.get();
        BigDecimal applied = consumeCap(req.householdId(), req.fiscalYear(),
                ExemptionScale.computeRawExemption(base, situation));
        BigDecimal net = base.subtract(applied).setScale(2, RoundingMode.HALF_UP);

        FeeAssessment calculated = new FeeAssessment(
                UUID.randomUUID(),
                req.referenceId(),
                req.citizenId(),
                req.householdId(),
                req.fiscalYear(),
                base,
                applied,
                net,
                situation.getCategory(),
                AssessmentStatus.CALCULATED,
                now
        );
        return FeeAssessmentDto.from(assessmentRepository.saveAndFlush(calculated));
    }

    /**
     * Recalcul planifié des dossiers EN_ATTENTE_REGISTRE_NATIONAL (reprise bornée).
     */
    @Scheduled(fixedDelayString = "${municity.exemption.recalculate-fixed-delay-ms:30000}")
    @Transactional
    public int recalculatePending() {
        List<FeeAssessment> pending = assessmentRepository
                .findByStatusAndRecalcAttemptsLessThanOrderByUpdatedAtAsc(
                        AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL, maxRecalcAttempts);
        int resolved = 0;
        for (FeeAssessment fa : pending) {
            FeeAssessmentDto dto = tryResolveDeferred(fa);
            if (dto.status() == AssessmentStatus.CALCULATED) {
                resolved++;
            }
        }
        return resolved;
    }

    @Transactional(readOnly = true)
    public Optional<FeeAssessmentDto> findByReference(String referenceId) {
        return assessmentRepository.findByReferenceId(referenceId).map(FeeAssessmentDto::from);
    }

    private FeeAssessmentDto tryResolveDeferred(FeeAssessment fa) {
        if (fa.getStatus() != AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL) {
            return FeeAssessmentDto.from(fa);
        }
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        Optional<HouseholdSituation> situationOpt = registryGateway.fetchSituation(fa.getHouseholdId());
        if (situationOpt.isEmpty()) {
            fa.incrementRecalcAttempt(now);
            return FeeAssessmentDto.from(assessmentRepository.saveAndFlush(fa));
        }

        HouseholdSituation situation = situationOpt.get();
        BigDecimal rawExemption = ExemptionScale.computeRawExemption(fa.getBaseAmountMad(), situation);
        BigDecimal applied = consumeCap(fa.getHouseholdId(), fa.getFiscalYear(), rawExemption);
        BigDecimal net = fa.getBaseAmountMad().subtract(applied).setScale(2, RoundingMode.HALF_UP);
        fa.applyCalculated(applied, net, situation.getCategory(), now);
        return FeeAssessmentDto.from(assessmentRepository.saveAndFlush(fa));
    }

    private BigDecimal consumeCap(String householdId, int fiscalYear, BigDecimal requestedExemptionMad) {
        if (requestedExemptionMad.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        HouseholdQuotaId quotaId = new HouseholdQuotaId(householdId, fiscalYear);
        if (quotaRepository.findByIdForUpdate(quotaId).isEmpty()) {
            try {
                quotaInitializer.ensureExists(quotaId, annualHouseholdCapMad);
            } catch (RuntimeException ignored) {
                // Un autre thread vient de créer et valider le quota dans une transaction concurrente.
            }
        }
        HouseholdExemptionQuota quota = quotaRepository.findByIdForUpdate(quotaId).orElseThrow();
        BigDecimal applied = quota.consumeUpToRemaining(requestedExemptionMad);
        quotaRepository.saveAndFlush(quota);
        return applied;
    }
}

