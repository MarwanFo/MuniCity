package ma.municity.tax.repository;

import ma.municity.tax.model.TaxReminderEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxReminderEventRepository extends JpaRepository<TaxReminderEvent, UUID> {
    Optional<TaxReminderEvent> findByNoticeIdAndMonthsOverdue(UUID noticeId, int monthsOverdue);
    List<TaxReminderEvent> findByCitizenIdOrderBySentAtDesc(String citizenId);
}

