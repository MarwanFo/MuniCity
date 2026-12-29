package ma.municity.service;

import jakarta.annotation.PostConstruct;
import jakarta.ejb.*;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import ma.municity.dto.FicheDemarche;
import ma.municity.dto.TableauBord;
import java.util.HashMap;
import java.util.List;

@Singleton
@Startup
@DependsOn("DonneesDemo")
@TransactionAttribute(TransactionAttributeType.REQUIRED)
public class CacheMunicipal {
    @EJB CatalogueService catalogue;
    @PersistenceContext EntityManager em;
    private List<FicheDemarche> fiches;
    private TableauBord tableau;

    @PostConstruct
    void charger() {
        var nouvelles = List.copyOf(catalogue.lister());
        var statuts = new HashMap<String, Long>();
        for (var ligne : em.createNamedQuery("Demande.parStatut", Object[].class).getResultList()) {
            statuts.put((String) ligne[0], (Long) ligne[1]);
        }
        tableau = new TableauBord(statuts,
                total("select count(a) from Agent a where a.actif = true"),
                total("select count(i) from Intervention i"),
                total("select count(p) from PieceJustificative p"),
                total("select count(d) from DerogationCompletude d where d.recueLe is null"),
                total("select count(e) from EvenementSortant e where e.publieLe is null"));
        fiches = nouvelles;
    }

    private long total(String requete) {
        return em.createQuery(requete, Long.class).getSingleResult();
    }

    @Asynchronous
    @Lock(LockType.WRITE)
    @TransactionAttribute(TransactionAttributeType.REQUIRES_NEW)
    public void actualiser() {
        charger();
    }

    @Lock(LockType.READ)
    public List<FicheDemarche> demarches() { return fiches; }

    @Lock(LockType.READ)
    public TableauBord tableau() { return tableau; }
}
