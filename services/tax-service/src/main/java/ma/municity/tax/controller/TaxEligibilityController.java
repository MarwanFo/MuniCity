package ma.municity.tax.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import ma.municity.tax.dto.TaxEligibilityDto;
import ma.municity.tax.dto.TaxpayerHistoryDto;
import ma.municity.tax.security.CallerIdentity;
import ma.municity.tax.service.TaxService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/taxpayers")
@Tag(name = "Éligibilité fiscale", description = "Contrôle d'éligibilité fiscale consommé par le cœur (B02)")
public class TaxEligibilityController {

    private final TaxService taxService;

    public TaxEligibilityController(TaxService taxService) {
        this.taxService = taxService;
    }

    @GetMapping("/{citizenId}/eligibility")
    @Operation(summary = "Vérifier l'éligibilité fiscale d'un contribuable")
    public TaxEligibilityDto checkEligibility(
            @PathVariable("citizenId") String citizenId,
            @RequestParam(name = "asOfDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            HttpServletRequest request) {
        return taxService.checkEligibility(citizenId, asOfDate, CallerIdentity.fromRequest(request));
    }

    @GetMapping("/{citizenId}/history")
    @Operation(summary = "Consulter l'historique fiscal complet d'un contribuable (F-18)")
    public TaxpayerHistoryDto getHistory(
            @PathVariable("citizenId") String citizenId,
            @RequestParam(name = "asOfDate", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate asOfDate,
            HttpServletRequest request) {
        return taxService.getTaxpayerHistory(citizenId, asOfDate, CallerIdentity.fromRequest(request));
    }
}

