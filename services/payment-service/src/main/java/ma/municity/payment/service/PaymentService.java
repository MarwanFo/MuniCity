package ma.municity.payment.service;

import ma.municity.payment.dto.CreatePaymentRequest;
import ma.municity.payment.dto.PaymentDto;
import ma.municity.payment.model.PaymentTransaction;
import ma.municity.payment.model.PaymentTransaction.PaymentMethod;
import ma.municity.payment.model.PaymentTransaction.PaymentStatus;
import ma.municity.payment.repository.PaymentTransactionRepository;
import ma.municity.payment.security.CallerIdentity;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    public static final ZoneId CASABLANCA = ZoneId.of("Africa/Casablanca");

    public record PaymentOutcome(PaymentDto dto, boolean created) {
    }

    private final PaymentTransactionRepository paymentRepository;
    private final DueAmountClient dueAmountClient;

    public PaymentService(PaymentTransactionRepository paymentRepository, DueAmountClient dueAmountClient) {
        this.paymentRepository = paymentRepository;
        this.dueAmountClient = dueAmountClient;
    }

    public PaymentOutcome createPayment(String idempotencyKey, CreatePaymentRequest req, CallerIdentity caller) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new PaymentServiceException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "L'en-tête Idempotency-Key est obligatoire.");
        }
        enforceCreatePermissions(req, caller);
        String requestHash = hashRequest(req);

        Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return verifyReplayOrConflict(existing.get(), requestHash);
        }

        try {
            return executeCreateInTransaction(idempotencyKey, req, requestHash);
        } catch (DataIntegrityViolationException raceEx) {
            // Deux appels simultanés avec la même clé d'idempotence : relire le gagnant.
            PaymentTransaction winner = paymentRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> raceEx);
            return verifyReplayOrConflict(winner, requestHash);
        }
    }

    @Transactional
    protected PaymentOutcome executeCreateInTransaction(
            String idempotencyKey, CreatePaymentRequest req, String requestHash) {
        Optional<PaymentTransaction> existing = paymentRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return verifyReplayOrConflict(existing.get(), requestHash);
        }

        if (paymentRepository.existsByReferenceIdAndStatus(req.referenceId(), PaymentStatus.PAID)) {
            throw new PaymentServiceException(HttpStatus.CONFLICT, "ALREADY_PAID",
                    "Cette référence a déjà été réglée.");
        }

        BigDecimal amountDue = dueAmountClient.resolveAmountDueMad(req.referenceId(), req.citizenId())
                .orElseThrow(() -> new PaymentServiceException(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND",
                        "Référence à régler introuvable."));

        OffsetDateTime now = OffsetDateTime.now(CASABLANCA);
        long seq = paymentRepository.nextReceiptSequence();
        String receiptNumber = String.format("QUIT-%d-%06d", now.getYear(), seq);
        UUID id = UUID.randomUUID();
        String paymentId = "pay-" + id.toString().substring(0, 8);

        PaymentTransaction tx = new PaymentTransaction(
                id,
                paymentId,
                req.referenceId(),
                req.citizenId(),
                amountDue.setScale(2, RoundingMode.HALF_UP),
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
        return new PaymentOutcome(PaymentDto.from(tx), true);
    }

    @Transactional(readOnly = true)
    public PaymentDto getPayment(String paymentId, CallerIdentity caller) {
        PaymentTransaction tx = loadAuthorized(paymentId, caller);
        return PaymentDto.from(tx);
    }

    @Transactional(readOnly = true)
    public List<PaymentDto> listPayments(CallerIdentity caller) {
        if (caller.isRegisseurOrStaff()) {
            return paymentRepository.findAllByOrderByCreatedAtDesc().stream().map(PaymentDto::from).toList();
        }
        if (caller.citizenId() == null || caller.citizenId().isBlank()) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Identifiant citoyen absent.");
        }
        return paymentRepository.findByCitizenIdOrderByCreatedAtDesc(caller.citizenId())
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
        if (!caller.isRegisseurOrStaff()
                && !(caller.roles().contains("CITOYEN") && tx.getCitizenId().equals(caller.citizenId()))) {
            throw new PaymentServiceException(HttpStatus.FORBIDDEN, "FORBIDDEN",
                    "Accès interdit à ce paiement.");
        }
        return tx;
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

