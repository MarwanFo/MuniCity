package ma.municity.dto;

import java.time.LocalDate;
import java.util.Locale;

public record FiltresDossiers(String numero, String nom, String demarche, String statut,
                              String annexe, LocalDate date, int page) {
    public static final int TAILLE = 10;

    public FiltresDossiers {
        numero = nettoyer(numero, 64);
        nom = nettoyer(nom, 201);
        demarche = nettoyer(demarche, 160);
        statut = nettoyer(statut, 40).toUpperCase(Locale.ROOT);
        annexe = nettoyer(annexe, 160);
        if (page < 1 || page > Integer.MAX_VALUE / TAILLE
                || (date != null && (date.getYear() < 1 || date.getYear() > 9999))) {
            throw new IllegalArgumentException();
        }
    }

    private static String nettoyer(String texte, int limite) {
        if (texte == null) return "";
        if (texte.length() > limite || texte.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException();
        }
        return texte.strip();
    }

    public boolean filtrePrive() {
        return !nom.isEmpty() || !demarche.isEmpty() || !statut.isEmpty() || !annexe.isEmpty() || date != null;
    }
}
