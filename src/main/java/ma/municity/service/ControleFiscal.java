package ma.municity.service;

import jakarta.enterprise.context.ApplicationScoped;
import java.time.OffsetDateTime;
import java.util.UUID;

@ApplicationScoped
public class ControleFiscal {
    public enum Etat { AUTORISE, BLOQUE, INDISPONIBLE }

    @jakarta.inject.Inject
    ClientPasserelle client;

    public ControleFiscal() {}

    ControleFiscal(String tokenUrl, String gateway, String secret) {
        client = new ClientPasserelle(tokenUrl,gateway,secret);
    }

    public Etat verifier(UUID citoyen, String correlation) {
        try {
            var resultat = client.consulter("taxpayers/"+citoyen+"/eligibility",correlation).asJsonObject();
            if (!citoyen.toString().equals(resultat.getString("citizenId"))) return Etat.INDISPONIBLE;
            OffsetDateTime.parse(resultat.getString("checkedAt"));
            String raison = resultat.getString("reason");
            if (resultat.getBoolean("eligible"))
                return "CLEAR".equals(raison) ? Etat.AUTORISE : Etat.INDISPONIBLE;
            if ("UNPAID_TAX_NOTICE".equals(raison) || "UNKNOWN_TAXPAYER".equals(raison)) return Etat.BLOQUE;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | RuntimeException e) {
            // Ne jamais journaliser le secret, le JWT ou les données fiscales.
            return Etat.INDISPONIBLE;
        }
        return Etat.INDISPONIBLE;
    }
}
