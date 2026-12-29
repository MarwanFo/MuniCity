package ma.municity.tax.repository;

import ma.municity.tax.model.TaxAsset;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TaxAssetRepository extends JpaRepository<TaxAsset, UUID> {
    List<TaxAsset> findByActiveTrueOrderByCreatedAtDesc();
    List<TaxAsset> findByCitizenIdOrderByCreatedAtDesc(String citizenId);
}

