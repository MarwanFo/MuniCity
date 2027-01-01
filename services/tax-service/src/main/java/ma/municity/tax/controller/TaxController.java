package ma.municity.tax.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.municity.tax.dto.CreateTaxAssetRequest;
import ma.municity.tax.dto.IssueNoticesRequest;
import ma.municity.tax.dto.IssueNoticesResponse;
import ma.municity.tax.dto.TaxAssetDto;
import ma.municity.tax.dto.TaxNoticeDto;
import ma.municity.tax.dto.TaxPenaltyRunResult;
import ma.municity.tax.security.CallerIdentity;
import ma.municity.tax.service.TaxService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/taxes")
@Tag(name = "Taxes locales", description = "Assiettes fiscales et émission annuelle unique des avis (F-15, F-16)")
public class TaxController {

    private final TaxService taxService;

    public TaxController(TaxService taxService) {
        this.taxService = taxService;
    }

    @PostMapping("/assets")
    @Operation(summary = "Créer une assiette fiscale (bien, activité commerciale ou enseigne)")
    public ResponseEntity<TaxAssetDto> createAsset(
            @Valid @RequestBody CreateTaxAssetRequest req,
            HttpServletRequest request) {
        CallerIdentity caller = CallerIdentity.fromRequest(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(taxService.createAsset(req, caller));
    }

    @GetMapping("/assets")
    @Operation(summary = "Lister les assiettes fiscales autorisées")
    public List<TaxAssetDto> listAssets(
            @RequestParam(name = "citizenId", required = false) String citizenId,
            HttpServletRequest request) {
        return taxService.listAssets(citizenId, CallerIdentity.fromRequest(request));
    }

    @PostMapping("/notices/issue")
    @Operation(summary = "Émettre les avis annuels (idempotent par assiette et année)")
    public IssueNoticesResponse issueAnnualNotices(
            @Valid @RequestBody IssueNoticesRequest req,
            HttpServletRequest request) {
        return taxService.issueAnnualNotices(req.fiscalYear(), req.assetId(), CallerIdentity.fromRequest(request));
    }

    @GetMapping("/notices")
    @Operation(summary = "Lister les avis de taxes autorisés")
    public List<TaxNoticeDto> listNotices(
            @RequestParam(name = "citizenId", required = false) String citizenId,
            HttpServletRequest request) {
        return taxService.listNotices(citizenId, CallerIdentity.fromRequest(request));
    }

    @GetMapping("/notices/{id}")
    @Operation(summary = "Consulter le détail d'un avis de taxe")
    public TaxNoticeDto getNotice(@PathVariable("id") UUID id, HttpServletRequest request) {
        return taxService.getNotice(id, CallerIdentity.fromRequest(request));
    }

    @PostMapping("/penalties/run")
    @Operation(summary = "Calculer les majorations RM-04 (10 % + 0,5 %/mois) et émettre les relances")
    public TaxPenaltyRunResult runPenalties(
            @RequestParam(name = "asOfDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            HttpServletRequest request) {
        return taxService.applyPenaltiesAndReminders(
                asOfDate,
                request.getHeader("X-Correlation-ID"),
                CallerIdentity.fromRequest(request)
        );
    }

    @PostMapping("/notices/{id}/pay")
    @Operation(summary = "Régulariser un avis (marqué PAID après encaissement)")
    public TaxNoticeDto markPaid(@PathVariable("id") UUID id, HttpServletRequest request) {
        return taxService.markNoticePaid(id, CallerIdentity.fromRequest(request));
    }
}

