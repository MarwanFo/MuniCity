package ma.municity.payment.repository;

import ma.municity.payment.model.FeeAssessment;
import ma.municity.payment.model.FeeAssessment.AssessmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface FeeAssessmentRepository extends JpaRepository<FeeAssessment, UUID> {
    Optional<FeeAssessment> findByReferenceId(String referenceId);
    List<FeeAssessment> findByStatusAndRecalcAttemptsLessThanOrderByUpdatedAtAsc(AssessmentStatus status, int maxAttempts);
}

