package ma.municity.payment.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.municity.payment.security.CallerIdentity;
import ma.municity.payment.service.PaymentServiceException;
import ma.municity.payment.dto.CalculateExemptionRequest;
import ma.municity.payment.dto.FeeAssessmentDto;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;
import ma.municity.payment.service.ExemptionCalculationService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/payments/exemptions")
public class ExemptionController {

    private final ExemptionCalculationService calculationService;

    public ExemptionController(ExemptionCalculationService calculationService) {
        this.calculationService = calculationService;
    }

    // Le montant de base et le foyer doivent provenir d'un acteur habilité.
    private static void requireStaff(HttpServletRequest request) {
        if (!CallerIdentity.fromRequest(request).isRegisseurOrStaff()) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Accès réservé au régisseur.");
        }
    }

    @PostMapping("/calculate")
    public ResponseEntity<FeeAssessmentDto> calculate(@Valid @RequestBody CalculateExemptionRequest req,
                                                       HttpServletRequest request) {
        requireStaff(request);
        FeeAssessmentDto dto = calculationService.calculateOrDefer(req);
        HttpStatus status = dto.status() == AssessmentStatus.EN_ATTENTE_REGISTRE_NATIONAL
                ? HttpStatus.ACCEPTED
                : HttpStatus.OK;
        return ResponseEntity.status(status).body(dto);
    }

    @PostMapping("/recalculate")
    public Map<String, Integer> recalculatePending(HttpServletRequest request) {
        requireStaff(request);
        int resolved = calculationService.recalculatePending();
        return Map.of("resolvedCount", resolved);
    }

    @GetMapping("/{referenceId}")
    public ResponseEntity<FeeAssessmentDto> getByReference(@PathVariable("referenceId") String referenceId,
                                                            HttpServletRequest request) {
        var caller = CallerIdentity.fromRequest(request);
        return calculationService.findByReference(referenceId)
                .map(dto -> {
                    if (!caller.canReadPaymentsOf(dto.citizenId())) {
                        throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Accès refusé.");
                    }
                    return ResponseEntity.ok(dto);
                })
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}

