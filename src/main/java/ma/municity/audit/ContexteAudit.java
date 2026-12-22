package ma.municity.audit;

import jakarta.enterprise.context.RequestScoped;
import java.util.UUID;

@RequestScoped
public class ContexteAudit {
    private String acteur="SYSTEME";
    private String ip="local";
    private String correlation=UUID.randomUUID().toString();
    private boolean refus;

    public void ouvrir(String auteur,String adresse,String id) {
        acteur=auteur;
        ip=adresse;
        correlation=id;
    }

    public String acteur() { return acteur; }
    public String ip() { return ip; }
    public String correlation() { return correlation; }
    public boolean refusTrace() { return refus; }
    public void refuser() { refus=true; }
}
