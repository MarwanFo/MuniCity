package ma.municity.tax.repository;

import ma.municity.tax.model.TaxNotice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaxNoticeRepository extends JpaRepository<TaxNotice, UUID> {
    Optional<TaxNotice> findByAssetIdAndFiscalYear(UUID assetId, int fiscalYear);
    List<TaxNotice> findByCitizenIdOrderByFiscalYearDescIssuedAtDesc(String citizenId);
    List<TaxNotice> findAllByOrderByFiscalYearDescIssuedAtDesc();
    List<TaxNotice> findByStatusInAndDueDateBefore(List<TaxNotice.NoticeStatus> statuses, LocalDate date);
}

