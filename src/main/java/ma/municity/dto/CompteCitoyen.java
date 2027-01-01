package ma.municity.dto;

// Le sujet Keycloak, l'adresse de notification et les identifiants internes restent dans le cœur.
public record CompteCitoyen(ProfilCitoyen profil, long version, boolean archive) {
}
