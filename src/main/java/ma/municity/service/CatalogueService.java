package ma.municity.service;

import jakarta.ejb.Stateless;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.FicheDemarche;
import ma.municity.model.Demarche;
import ma.municity.model.ExigencePiece;

import java.util.List;
import java.util.Optional;

@Stateless
public class CatalogueService {

    @PersistenceContext(unitName = "municity")
    EntityManager em;

    public List<FicheDemarche> lister() {
        return publiees(null);
    }

    public Optional<FicheDemarche> consulter(String code) {
        if (code == null || code.isBlank()) {
            return Optional.empty();
        }
        return publiees(code).stream().findFirst();
    }

    private List<FicheDemarche> publiees(String code) {
        return em.createNamedQuery("Demarche.publiees", Demarche.class)
                .setHint("jakarta.persistence.loadgraph", em.getEntityGraph("Demarche.catalogue"))
                .setParameter("toutes", code == null)
                .setParameter("code", code)
                .getResultList().stream()
                .map(d -> new FicheDemarche(d.getCode(), d.getLibelle(),
                        d.getService().getCode(), d.getService().getNom(),
                        d.getDelaiJours(), d.getFraisMad(), pieces(d, true), pieces(d, false)))
                .toList();
    }

    private static List<String> pieces(Demarche demarche, boolean obligatoires) {
        return demarche.getExigences().stream()
                .filter(piece -> piece.isObligatoire() == obligatoires)
                .map(ExigencePiece::getLibelle)
                .sorted()
                .toList();
    }
}
