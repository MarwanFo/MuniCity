package ma.municity.dto;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public record ProfilCitoyen(String prenom, String nom, String cin, String rue, String ville,
                            String codePostal, String adultes, String mineurs) {

    public ProfilCitoyen {
        prenom = nettoyer(prenom);
        nom = nettoyer(nom);
        cin = nettoyer(cin).toUpperCase(Locale.ROOT);
        rue = nettoyer(rue);
        ville = nettoyer(ville);
        codePostal = nettoyer(codePostal);
        adultes = nettoyer(adultes);
        mineurs = nettoyer(mineurs);
    }

    private static String nettoyer(String valeur) {
        return Objects.toString(valeur, "").strip();
    }

    public Map<String, String> champs() {
        return Map.of("prenom", prenom, "nom", nom, "cin", cin, "rue", rue, "ville", ville,
                "codePostal", codePostal, "adultes", adultes, "mineurs", mineurs);
    }

    public Map<String, String> erreurs() {
        Map<String, String> erreurs = new LinkedHashMap<>();
        Map<String, String> valeurs = champs();
        for (String cle : new String[]{"prenom", "nom", "ville", "rue"}) {
            int limite = cle.equals("rue") ? 255 : 100;
            String valeur = valeurs.get(cle);
            if (valeur.isBlank() || valeur.length() > limite || valeur.chars().anyMatch(Character::isISOControl)) {
                erreurs.put(cle, "Saisissez un texte de 1 à " + limite + " caractères.");
            }
        }
        if (!cin.matches("[A-Z0-9]{1,32}")) {
            erreurs.put("cin", "Utilisez uniquement des lettres et des chiffres, sans espace.");
        }
        if (!codePostal.matches("[0-9]{5}")) {
            erreurs.put("codePostal", "Saisissez les 5 chiffres du code postal.");
        }
        for (String cle : new String[]{"adultes", "mineurs"}) {
            if (!valeurs.get(cle).matches("[0-9]{1,9}")) {
                erreurs.put(cle, "Saisissez un nombre entier positif ou zéro.");
            }
        }
        if (adultes.matches("0+") && mineurs.matches("0+")) {
            erreurs.put("adultes", "Comptez au moins une personne dans votre foyer, vous compris.");
        }
        return erreurs;
    }
}
