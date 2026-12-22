package ma.municity.tax.service;

import ma.municity.tax.dto.CreateTaxAssetRequest;
import ma.municity.tax.dto.IssueNoticesResponse;
import ma.municity.tax.dto.TaxAssetDto;
import ma.municity.tax.dto.TaxEligibilityDto;
import ma.municity.tax.dto.TaxNoticeDto;
import ma.municity.tax.model.TaxAsset;
import ma.municity.tax.model.TaxNotice;
import ma.municity.tax.model.TaxNotice.NoticeStatus;
import ma.municity.tax.repository.TaxAssetRepository;
import ma.municity.tax.repository.TaxNoticeRepository;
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

    public TaxService(TaxAssetRepository assetRepository, TaxNoticeRepository noticeRepository) {
        this.assetRepository = assetRepository;
        this.noticeRepository = noticeRepository;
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
    public TaxEligibilityDto checkEligibility(String citizenId, CallerIdentity caller) {
        caller.requireCanReadCitizen(citizenId);
        List<TaxNotice> notices = noticeRepository.findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(citizenId);
        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        if (notices.isEmpty() && assetRepository.findByCitizenIdOrderByCreatedAtDesc(citizenId).isEmpty()) {
            return new TaxEligibilityDto(citizenId, false, "UNKNOWN_TAXPAYER", now);
        }
        LocalDate cutoff = now.toLocalDate().minusMonths(12);
        boolean hasBlocked = notices.stream()
                .anyMatch(n -> (n.getStatus() == NoticeStatus.TO_PAY || n.getStatus() == NoticeStatus.OVERDUE)
                        && n.getDueDate().isBefore(cutoff));
        if (hasBlocked) {
            return new TaxEligibilityDto(citizenId, false, "UNPAID_TAX_NOTICE", now);
        }
        return new TaxEligibilityDto(citizenId, true, "CLEAR", now);
    }
}

