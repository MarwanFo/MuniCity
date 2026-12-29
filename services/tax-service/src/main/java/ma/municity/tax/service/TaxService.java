package ma.municity.tax.service;

import ma.municity.tax.dto.CreateTaxAssetRequest;
import ma.municity.tax.dto.IssueNoticesResponse;
import ma.municity.tax.dto.TaxAssetDto;
import ma.municity.tax.dto.TaxEligibilityDto;
import ma.municity.tax.dto.TaxNoticeDto;
import ma.municity.tax.dto.TaxPenaltyRunResult;
import ma.municity.tax.dto.TaxpayerHistoryDto;
import ma.municity.tax.model.TaxAsset;
import ma.municity.tax.model.TaxNotice;
import ma.municity.tax.model.TaxNotice.NoticeStatus;
import ma.municity.tax.model.TaxReminderEvent;
import ma.municity.tax.repository.TaxAssetRepository;
import ma.municity.tax.repository.TaxNoticeRepository;
import ma.municity.tax.repository.TaxReminderEventRepository;
import ma.municity.tax.security.CallerIdentity;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class TaxService {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");
    private static final BigDecimal HUNDRED = new BigDecimal("100");

    private final TaxAssetRepository assetRepository;
    private final TaxNoticeRepository noticeRepository;
    private final TaxReminderEventRepository reminderRepository;
    private final TaxEventPublisher eventPublisher;

    public TaxService(TaxAssetRepository assetRepository,
                      TaxNoticeRepository noticeRepository,
                      TaxReminderEventRepository reminderRepository,
                      TaxEventPublisher eventPublisher) {
        this.assetRepository = assetRepository;
        this.noticeRepository = noticeRepository;
        this.reminderRepository = reminderRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public TaxAssetDto createAsset(CreateTaxAssetRequest req, CallerIdentity caller) {
        if (!caller.canManageTaxes()) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul l'administrateur fiscal peut enregistrer une assiette.");
        }
        UUID id = UUID.randomUUID();
        String ref = "ASS-" + id.toString().substring(0, 8).toUpperCase();
        TaxAsset asset = new TaxAsset(
                id,
                ref,
                req.citizenId().trim(),
                req.householdId().trim(),
                req.assetType(),
                req.label().trim(),
                req.taxBaseMad().setScale(2, RoundingMode.HALF_UP),
                req.ratePercent().setScale(2, RoundingMode.HALF_UP),
                true,
                OffsetDateTime.now(CASABLANCA)
        );
        return TaxAssetDto.from(assetRepository.save(asset));
    }

    @Transactional(readOnly = true)
    public List<TaxAssetDto> listAssets(String citizenIdFilter, CallerIdentity caller) {
        if (caller.isStaff()) {
            List<TaxAsset> assets = (citizenIdFilter != null && !citizenIdFilter.isBlank())
                    ? assetRepository.findByCitizenIdOrderByCreatedAtDesc(citizenIdFilter.trim())
                    : assetRepository.findByActiveTrueOrderByCreatedAtDesc();
            return assets.stream().map(TaxAssetDto::from).toList();
        }
        if (citizenIdFilter != null && !citizenIdFilter.isBlank()) {
            caller.requireCanReadCitizen(citizenIdFilter.trim());
        }
        if (caller.citizenId() == null || caller.citizenId().isBlank()) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Identifiant citoyen absent du jeton.");
        }
        return assetRepository.findByCitizenIdOrderByCreatedAtDesc(caller.citizenId())
                .stream().map(TaxAssetDto::from).toList();
    }

    /**
     * Émission annuelle unique par assiette et exercice (F-16).
     * Deux appels pour la même assiette et la même année retournent le même avis unique.
     */
    @Transactional
    public IssueNoticesResponse issueAnnualNotices(int fiscalYear, UUID singleAssetId, CallerIdentity caller) {
        if (!caller.canManageTaxes()) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul l'administrateur fiscal peut émettre les avis annuels.");
        }

        List<TaxAsset> targets;
        if (singleAssetId != null) {
            TaxAsset asset = assetRepository.findById(singleAssetId)
                    .orElseThrow(() -> new TaxServiceException(HttpStatus.NOT_FOUND, "ASSET_NOT_FOUND",
                            "Assiette fiscale introuvable."));
            targets = List.of(asset);
        } else {
            targets = assetRepository.findByActiveTrueOrderByCreatedAtDesc();
        }

        int created = 0;
        int existing = 0;
        List<TaxNoticeDto> results = new ArrayList<>();
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);

        for (TaxAsset asset : targets) {
            if (!asset.isActive()) {
                continue;
            }
            Optional<TaxNotice> alreadyIssued = noticeRepository.findByAssetIdAndFiscalYear(asset.getId(), fiscalYear);
            if (alreadyIssued.isPresent()) {
                existing++;
                results.add(TaxNoticeDto.from(alreadyIssued.get()));
                continue;
            }

            BigDecimal principal = asset.getTaxBaseMad()
                    .multiply(asset.getRatePercent())
                    .divide(HUNDRED, 2, RoundingMode.HALF_UP);
            UUID noticeId = UUID.randomUUID();
            String reference = "AVIS-" + fiscalYear + "-" + noticeId.toString().substring(0, 6).toUpperCase();
            LocalDate dueDate = LocalDate.of(fiscalYear, 6, 30);

            TaxNotice notice = new TaxNotice(
                    noticeId,
                    reference,
                    asset.getId(),
                    asset.getCitizenId(),
                    asset.getHouseholdId(),
                    fiscalYear,
                    principal,
                    BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    principal,
                    dueDate,
                    NoticeStatus.TO_PAY,
                    now
            );
            noticeRepository.saveAndFlush(notice);
            created++;
            results.add(TaxNoticeDto.from(notice));
        }

        return new IssueNoticesResponse(fiscalYear, created, existing, results);
    }

    @Transactional(readOnly = true)
    public List<TaxNoticeDto> listNotices(String citizenIdFilter, CallerIdentity caller) {
        if (caller.isStaff()) {
            List<TaxNotice> list = (citizenIdFilter != null && !citizenIdFilter.isBlank())
                    ? noticeRepository.findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(citizenIdFilter.trim())
                    : noticeRepository.findAllByOrderByFiscalYearDescIssuedAtDesc();
            return list.stream().map(TaxNoticeDto::from).toList();
        }
        if (citizenIdFilter != null && !citizenIdFilter.isBlank()) {
            caller.requireCanReadCitizen(citizenIdFilter.trim());
        }
        if (caller.citizenId() == null || caller.citizenId().isBlank()) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Identifiant citoyen absent du jeton.");
        }
        return noticeRepository.findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(caller.citizenId())
                .stream().map(TaxNoticeDto::from).toList();
    }

    @Transactional(readOnly = true)
    public TaxNoticeDto getNotice(UUID noticeId, CallerIdentity caller) {
        TaxNotice notice = noticeRepository.findById(noticeId)
                .orElseThrow(() -> new TaxServiceException(HttpStatus.NOT_FOUND, "NOTICE_NOT_FOUND",
                        "Avis d'imposition introuvable."));
        caller.requireCanReadCitizen(notice.getCitizenId());
        return TaxNoticeDto.from(notice);
    }

    @Transactional(readOnly = true)
    public TaxEligibilityDto checkEligibility(String citizenId, LocalDate asOfDateOverride, CallerIdentity caller) {
        caller.requireCanReadCitizen(citizenId);
        List<TaxNotice> notices = noticeRepository.findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(citizenId);
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        if (notices.isEmpty() && assetRepository.findByCitizenIdOrderByCreatedAtDesc(citizenId).isEmpty()) {
            return new TaxEligibilityDto(citizenId, false, "UNKNOWN_TAXPAYER", now);
        }
        LocalDate evaluationDate = asOfDateOverride != null ? asOfDateOverride : now.toLocalDate();
        boolean hasBlocked = notices.stream()
                .anyMatch(n -> (n.getStatus() == NoticeStatus.TO_PAY || n.getStatus() == NoticeStatus.OVERDUE)
                        && TaxPenaltyCalculator.blocksCommercialAuthorization(n.getDueDate(), evaluationDate));
        if (hasBlocked) {
            return new TaxEligibilityDto(citizenId, false, "UNPAID_TAX_NOTICE", now);
        }
        return new TaxEligibilityDto(citizenId, true, "CLEAR", now);
    }

    /**
     * Applique les majorations RM-04 (10 % + 0,5 %/mois) et émet une relance unique par mois de retard.
     */
    @Transactional
    public TaxPenaltyRunResult applyPenaltiesAndReminders(LocalDate asOfDate, String correlationId, CallerIdentity caller) {
        if (!caller.canManageTaxes()) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul l'administrateur fiscal peut exécuter le calcul des majorations.");
        }
        LocalDate effectiveDate = asOfDate != null ? asOfDate : LocalDate.now(CASABLANCA);
        String cid = (correlationId == null || correlationId.isBlank()) ? UUID.randomUUID().toString() : correlationId;
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);

        List<TaxNotice> overdue = noticeRepository.findByStatusInAndDueDateBefore(
                List.of(NoticeStatus.TO_PAY, NoticeStatus.OVERDUE), effectiveDate);

        int remindersPublished = 0;
        List<TaxNoticeDto> updatedDtos = new ArrayList<>();

        for (TaxNotice notice : overdue) {
            TaxPenaltyCalculator.PenaltyBreakdown breakdown = TaxPenaltyCalculator.calculate(
                    notice.getPrincipalAmountMad(), notice.getDueDate(), effectiveDate);
            notice.applyOverduePenalty(breakdown.penaltyMad(), breakdown.totalMad());

            if (reminderRepository.findByNoticeIdAndMonthsOverdue(notice.getId(), breakdown.completedMonthsOverdue()).isEmpty()) {
                UUID eventId = UUID.randomUUID();
                TaxReminderEvent reminder = new TaxReminderEvent(
                        eventId,
                        notice.getId(),
                        notice.getCitizenId(),
                        breakdown.completedMonthsOverdue(),
                        breakdown.penaltyMad(),
                        breakdown.totalMad(),
                        cid,
                        now
                );
                reminderRepository.save(reminder);
                notice.markReminderSent(breakdown.completedMonthsOverdue(), now);
                eventPublisher.publishTaxOverdueReminder(eventId, notice, breakdown.completedMonthsOverdue(), cid);
                remindersPublished++;
            }
            noticeRepository.save(notice);
            updatedDtos.add(TaxNoticeDto.from(notice));
        }

        return new TaxPenaltyRunResult(effectiveDate, updatedDtos.size(), remindersPublished, updatedDtos);
    }

    /**
     * Régularisation d'un avis (paiement reçu), levant le blocage commercial s'il n'existe plus d'impayé > 12 mois.
     */
    @Transactional
    public TaxNoticeDto markNoticePaid(UUID noticeId, CallerIdentity caller) {
        if (!caller.canManageTaxes() && !caller.roles().contains("REGISSEUR")) {
            throw new TaxServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul le régisseur ou un service interne peut solder un avis.");
        }
        TaxNotice notice = noticeRepository.findById(noticeId)
                .orElseThrow(() -> new TaxServiceException(HttpStatus.NOT_FOUND, "NOTICE_NOT_FOUND",
                        "Avis d'imposition introuvable."));
        if (notice.getStatus() == NoticeStatus.CANCELLED) {
            throw new TaxServiceException(HttpStatus.CONFLICT, "NOTICE_CANCELLED",
                    "Un avis annulé ne peut pas être régularisé.");
        }
        if (notice.getStatus() != NoticeStatus.PAID) {
            notice.markPaid(OffsetDateTime.now(CASABLANCA));
            noticeRepository.save(notice);
        }
        return TaxNoticeDto.from(notice);
    }

    @Transactional(readOnly = true)
    public TaxpayerHistoryDto getTaxpayerHistory(String citizenId, LocalDate asOfDateOverride, CallerIdentity caller) {
        caller.requireCanReadCitizen(citizenId);
        TaxEligibilityDto eligibility = checkEligibility(citizenId, asOfDateOverride, caller);
        List<TaxAssetDto> assets = assetRepository.findByCitizenIdOrderByCreatedAtDesc(citizenId)
                .stream().map(TaxAssetDto::from).toList();
        List<TaxNoticeDto> notices = noticeRepository.findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(citizenId)
                .stream().map(TaxNoticeDto::from).toList();
        List<TaxpayerHistoryDto.ReminderSummary> reminders = reminderRepository.findByCitizenIdOrderBySentAtDesc(citizenId)
                .stream().map(TaxpayerHistoryDto.ReminderSummary::from).toList();
        return new TaxpayerHistoryDto(citizenId, eligibility, assets, notices, reminders);
    }
}

