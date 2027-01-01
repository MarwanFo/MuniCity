package ma.municity.config;

import jakarta.enterprise.context.RequestScoped;

import java.util.UUID;

@RequestScoped
public class Correlation {

    private String id = UUID.randomUUID().toString();

    public void reprendre(String entete) {
        if (entete != null && entete.matches("[a-zA-Z0-9._:-]{1,128}")) {
            id = entete;
        }
    }

    public String id() {
        return id;
    }
}
