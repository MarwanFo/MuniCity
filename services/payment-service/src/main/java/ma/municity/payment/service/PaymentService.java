package ma.municity.payment.service;

import ma.municity.payment.dto.CreatePaymentRequest;
import ma.municity.payment.dto.DailyReconciliationDto;
import ma.municity.payment.dto.PaymentDto;
import ma.municity.payment.dto.RefundDto;
import ma.municity.payment.dto.RefundRequest;
import ma.municity.payment.model.PaymentRefund;
import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.model.PaymentTransaction.PaymentMethod;
import ma.municity.payment.model.PaymentTransaction.PaymentStatus;
import ma.municity.payment.repository.PaymentRefundRepository;
import ma.municity.payment.repository.PaymentTransactionRepository;
import ma.municity.payment.security.CallerIdentity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    public record PaymentOutcome(PaymentDto dto, boolean created) {
    }

    private final PaymentTransactionRepository paymentRepository;
    private final PaymentRefundRepository refundRepository;
    private final PaymentOutboxService outboxService;
    private final DueAmountClient dueAmountClient;
    private final TransactionTemplate transactions;

    public PaymentService(
            PaymentTransactionRepository paymentRepository,
            PaymentRefundRepository refundRepository,
            PaymentOutboxService outboxService,
            DueAmountClient dueAmountClient,
            TransactionTemplate transactions) {
        this.transactions = transactions;
        this.paymentRepository = paymentRepository;
        this.refundRepository = refundRepository;
        this.outboxService = outboxService;
        this.dueAmountClient = dueAmountClient;
    }

    public PaymentOutcome createPayment(String idempotencyKey, CreatePaymentRequest req, CallerIdentity caller) {
        validateIdempotencyKey(idempotencyKey);
        enforceCreatePermissions(req, caller);
        String requestHash = hashRequest(req);

        Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return verifyReplayOrConflict(existing.get(), requestHash);
        }

        try {
            return transactions.execute(status -> executeCreateInTransaction(idempotencyKey, req, requestHash));
        } catch (DataIntegrityViolationException raceEx) {
            // Deux appels simultanés avec la même clé d'idempotence : relire le gagnant.
            var winner = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (winner.isPresent()) {
                return verifyReplayOrConflict(winner.get(), requestHash);
            }
            if (paymentRepository.existsByReferenceIdAndStatus(req.referenceId(), PaymentStatus.PAID)) {
                throw new PaymentServiceException(HttpStatus.CONFLICT, "ALREADY_PAID",
                        "Cette référence a déjà été réglée.");
            }
            throw raceEx;
        }
    }

    private PaymentOutcome executeCreateInTransaction(
            String idempotencyKey, CreatePaymentRequest req, String requestHash) {
        Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return verifyReplayOrConflict(existing.get(), requestHash);
        }

        var due = dueAmountClient.resolve(req.referenceId(), req.citizenId())
                .orElseThrow(() -> new PaymentServiceException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                        "Référence à régler introuvable."));

        if (paymentRepository.existsByReferenceIdAndStatus(due.reference(), PaymentStatus.PAID)) {
            // Une transaction concurrente a pu aboutir entre les deux lectures.
            var winner = paymentRepository.findByIdempotencyKey(idempotencyKey);
            if (winner.isPresent()) {
                return verifyReplayOrConflict(winner.get(), requestHash);
            }
            throw new PaymentServiceException(HttpStatus.CONFLICT, "ALREADY_PAID",
                    "Cette référence a déjà été réglée.");
        }

        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        long seq = paymentRepository.nextReceiptSequence();
        String receiptNumber = String.format("QUIT-%d-%06d", now.getYear(), seq);
        UUID id = UUID.randomUUID();
        String paymentId = "pay-" + id.toString().substring(0, 8);

        PaymentTransaction tx = new PaymentTransaction(
                id,
                paymentId,
                due.reference(),
                req.citizenId(),
                due.amountMad().setScale(2, RoundingMode.HALF_UP),
                "MAD",
                req.method(),
                PaymentStatus.PAID,
                idempotencyKey,
                requestHash,
                receiptNumber,
                now,
                now
        );
        paymentRepository.saveAndFlush(tx);
        if (due.noticeId() != null) {
            outboxService.recordTaxPaid(tx, due.noticeId());
        }
        return new PaymentOutcome(PaymentDto.from(tx), true);
    }

    @Transactional
    public RefundDto refundPayment(String paymentId, String idempotencyKey, RefundRequest req, CallerIdentity caller) {
        if (!caller.isRegisseurOrStaff()) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Seul le régisseur peut effectuer un remboursement.");
        }
        validateIdempotencyKey(idempotencyKey);
        PaymentTransaction tx = paymentRepository.findLockedByPaymentId(paymentId)
                .orElseThrow(() -> new PaymentServiceException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                        "Paiement introuvable."));

        BigDecimal refundAmount = req.amountMad().setScale(2, RoundingMode.HALF_UP);
        var existing = refundRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            var previous = existing.get();
            if (!previous.getPaymentId().equals(paymentId)
                    || previous.getAmountMad().compareTo(refundAmount) != 0
                    || !previous.getReason().equals(req.reason().trim())) {
                throw new PaymentServiceException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                        "La clé correspond à un autre remboursement.");
            }
            return RefundDto.from(previous);
        }
        if (refundAmount.compareTo(tx.remainingRefundableMad()) > 0) {
            throw new PaymentServiceException(HttpStatus.CONFLICT, "REFUND_EXCEEDS_PAID",
                    "Le montant remboursé ne peut pas dépasser le montant payé.");
        }

        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        tx.applyRefund(refundAmount);
        paymentRepository.saveAndFlush(tx);

        PaymentRefund refund = new PaymentRefund(
                UUID.randomUUID(),
                paymentId,
                idempotencyKey,
                refundAmount,
                req.reason().trim(),
                caller.sub() != null ? caller.sub() : "regisseur",
                now
        );
        refundRepository.saveAndFlush(refund);
        return RefundDto.from(refund);
    }

    @Transactional(readOnly = true)
    public DailyReconciliationDto reconcileDay(LocalDate date, CallerIdentity caller) {
        if (!caller.isRegisseurOrStaff()) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Accès réservé au régisseur ou à l'administrateur.");
        }
        LocalDate target = date != null ? date : LocalDate.now(CASABLANCA);
        OffsetDateTime start = target.atStartOfDay(CASABLANCA).toOffsetDateTime();
        OffsetDateTime end = target.plusDays(1).atStartOfDay(CASABLANCA).toOffsetDateTime().minusNanos(1);

        List<PaymentTransaction> payments = paymentRepository.findByPaidAtBetween(start, end);
        List<PaymentRefund> refunds = refundRepository.findByCreatedAtBetween(start, end);

        Map<PaymentMethod, BigDecimal> byMethod = new EnumMap<>(PaymentMethod.class);
        for (PaymentMethod m : PaymentMethod.values()) {
            byMethod.put(m, BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        }

        BigDecimal totalCollected = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        for (PaymentTransaction p : payments) {
            totalCollected = totalCollected.add(p.getAmountMad());
            byMethod.put(p.getMethod(), byMethod.get(p.getMethod()).add(p.getAmountMad()));
        }

        BigDecimal totalRefunded = refunds.stream()
                .map(PaymentRefund::getAmountMad)
                .reduce(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP), BigDecimal::add);

        BigDecimal netBalance = totalCollected.subtract(totalRefunded).setScale(2, RoundingMode.HALF_UP);
        Map<String, BigDecimal> methodMap = new LinkedHashMap<>();
        byMethod.forEach((k, v) -> methodMap.put(k.name(), v));

        return new DailyReconciliationDto(
                target,
                payments.size(),
                refunds.size(),
                totalCollected,
                totalRefunded,
                netBalance,
                methodMap
        );
    }

    @Transactional(readOnly = true)
    public PaymentDto getPayment(String paymentId, CallerIdentity caller) {
        PaymentTransaction tx = loadAuthorized(paymentId, caller);
        return PaymentDto.from(tx);
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> listPayments(CallerIdentity caller, String citizenId) {
        boolean filtered = citizenId != null && !citizenId.isBlank();
        if (!filtered && caller.isRegisseurOrStaff()) {
            return paymentRepository.findAllByOrderByCreatedAtDesc().stream().map(PaymentDto::from).toList();
        }
        String owner = filtered ? citizenId : caller.citizenId();
        if (!caller.canReadPaymentsOf(owner)) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN", "Accès interdit.");
        }
        return paymentRepository.findByCitizenIdOrderByCreatedAtDesc(owner)
                .stream().map(PaymentDto::from).toList();
    }

    @Transactional(readOnly = true)
    public byte[] generateReceiptPdf(String paymentId, CallerIdentity caller) {
        PaymentTransaction tx = loadAuthorized(paymentId, caller);
        if (tx.getStatus() != PaymentStatus.PAID || tx.getReceiptNumber() == null) {
            throw new PaymentServiceException(HttpStatus.CONFLICT, "RECEIPT_UNAVAILABLE",
                    "Aucune quittance disponible pour ce paiement.");
        }
        return ReceiptPdfGenerator.generate(tx);
    }

    private PaymentTransaction loadAuthorized(String paymentId, CallerIdentity caller) {
        PaymentTransaction tx = paymentRepository.findByPaymentId(paymentId)
                .orElseThrow(() -> new PaymentServiceException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                        "Paiement introuvable."));
        if (!caller.canReadPaymentsOf(tx.getCitizenId())) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Accès interdit à ce paiement.");
        }
        return tx;
    }

    private static void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank() || key.length() > 128) {
            throw new PaymentServiceException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Idempotency-Key est obligatoire et limité à 128 caractères.");
        }
    }

    private static void enforceCreatePermissions(CreatePaymentRequest req, CallerIdentity caller) {
        if (caller.isRegisseurOrStaff()) {
            return;
        }
        if (caller.roles().contains("CITOYEN")) {
            if (!req.citizenId().equals(caller.citizenId())) {
                throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Un citoyen ne peut payer que ses propres dossiers.");
            }
            if (req.method() == PaymentMethod.CASH) {
                throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                        "Le paiement en espèces est réservé au régisseur au guichet.");
            }
            return;
        }
        throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                "Rôle insuffisant pour effectuer un paiement.");
    }

    private static PaymentOutcome verifyReplayOrConflict(PaymentTransaction existing, String requestHash) {
        if (!existing.getRequestHash().equals(requestHash)) {
            throw new PaymentServiceException(HttpStatus.CONFLICT, "IDEMPOTENCY_CONFLICT",
                    "La clé d'idempotence a déjà été utilisée pour une autre opération.");
        }
        return new PaymentOutcome(PaymentDto.from(existing), false);
    }

    private static String hashRequest(CreatePaymentRequest req) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            String canonical = req.referenceId() + "|" + req.citizenId() + "|" + req.method() + "|" + req.currency();
            byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

