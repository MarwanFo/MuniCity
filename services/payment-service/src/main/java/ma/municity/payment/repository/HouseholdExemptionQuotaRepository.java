package ma.municity.payment.repository;

import jakarta.persistence.LockModeType;
import ma.municity.payment.model.HouseholdExemptionQuota;
import ma.municity.payment.model.HouseholdQuotaId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HouseholdExemptionQuotaRepository extends JpaRepository<HouseholdExemptionQuota, HouseholdQuotaId> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT q FROM HouseholdExemptionQuota q WHERE q.id = :id")
    Optional<HouseholdExemptionQuota> findByIdForUpdate(@Param("id") HouseholdQuotaId id);
}

