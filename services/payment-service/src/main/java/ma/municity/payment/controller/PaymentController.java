package ma.municity.payment.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import ma.municity.payment.dto.CreatePaymentRequest;
import ma.municity.payment.dto.DailyReconciliationDto;
import ma.municity.payment.dto.PaymentDto;
import ma.municity.payment.dto.RefundDto;
import ma.municity.payment.dto.RefundRequest;
import ma.municity.payment.security.CallerIdentity;
import ma.municity.payment.service.PaymentService;
import ma.municity.payment.service.PaymentService.PaymentOutcome;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public ResponseEntity<PaymentDto> createPayment(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreatePaymentRequest req,
            HttpServletRequest request) {
        PaymentOutcome outcome = paymentService.createPayment(
                idempotencyKey, req, CallerIdentity.fromRequest(request));
        HttpStatus status = outcome.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(outcome.dto());
    }

    @GetMapping
    public List<PaymentDto> listPayments(HttpServletRequest request,
            @RequestParam(name = "citizenId", required = false) String citizenId) {
        return paymentService.listPayments(CallerIdentity.fromRequest(request), citizenId);
    }

    @GetMapping("/{id}")
    public PaymentDto getPayment(@PathVariable("id") String id, HttpServletRequest request) {
        return paymentService.getPayment(id, CallerIdentity.fromRequest(request));
    }

    @PostMapping("/{id}/refund")
    public RefundDto refundPayment(
            @PathVariable("id") String id,
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody RefundRequest req,
            HttpServletRequest request) {
        return paymentService.refundPayment(id, idempotencyKey, req, CallerIdentity.fromRequest(request));
    }

    @GetMapping("/reconciliation")
    public DailyReconciliationDto reconcileDay(
            @RequestParam(name = "date", required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            HttpServletRequest request) {
        return paymentService.reconcileDay(date, CallerIdentity.fromRequest(request));
    }

    @GetMapping(value = "/{id}/receipt.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadReceiptPdf(@PathVariable("id") String id, HttpServletRequest request) {
        byte[] pdf = paymentService.generateReceiptPdf(id, CallerIdentity.fromRequest(request));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"quittance-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }
}

