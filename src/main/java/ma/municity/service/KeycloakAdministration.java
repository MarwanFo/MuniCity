package ma.municity.service;

import jakarta.annotation.Resource;
import jakarta.annotation.security.RolesAllowed;
import jakarta.ejb.*;
import jakarta.json.*;
import ma.municity.dto.Administration.Role;
import ma.municity.dto.Administration.Utilisateur;

import java.io.IOException;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.*;
import java.time.Duration;
import java.util.*;

import static java.nio.charset.StandardCharsets.UTF_8;

@Stateless
@RolesAllowed("ADMIN")
@TransactionAttribute(TransactionAttributeType.NOT_SUPPORTED)
public class KeycloakAdministration {
    private static final HttpClient CLIENT = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    private static final String ADMIN = "/admin/realms/municity";
    private final String base;
    private final String client;
    private final String secret;
    private final boolean demo;
    private final HttpClient transport;

    public KeycloakAdministration() {
        this(System.getenv("MUNICITY_KC_URL"), System.getenv("MUNICITY_KC_CLIENT_ID"),
                System.getenv("MUNICITY_KC_CLIENT_SECRET"),
                Boolean.parseBoolean(System.getenv("MUNICITY_KC_DEMO")), CLIENT);
    }

    KeycloakAdministration(String base, String client, String secret, boolean demo, HttpClient transport) {
        this.base = base;
        this.client = client;
        this.secret = secret;
        this.demo = demo;
        this.transport = transport;
    }

    @Resource
    SessionContext contexte;

    public Utilisateur chercher(String login) {
        String nom = identifiant(login);
        String jeton = jeton();
        JsonArray comptes = appel(jeton, "GET", "/users?exact=true&username=" + encoder(nom), null).asJsonArray();
        if (comptes.size() != 1) throw new AdministrationRefusee(404, "Compte introuvable.");
        JsonObject compte = comptes.getJsonObject(0);
        verifierCompte(compte);
        String id = identifiantCompte(compte.getString("id"));
        JsonArray droits = appel(jeton, "GET", cheminRoles(id), null).asJsonArray();
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (Role role : Role.values()) {
            if (droits.stream().anyMatch(r -> role.name().equals(r.asJsonObject().getString("name")))) {
                roles.add(role);
            }
        }
        return new Utilisateur(id, compte.getString("username"), compte.getBoolean("enabled"), roles);
    }

    public void creer(String login) {
        String nom = identifiant(login);
        appel(jeton(), "POST", "/users", Json.createObjectBuilder()
                .add("username", nom).add("enabled", false).build());
    }

    public void activer(String id, boolean actif) {
        String jeton = autoriserModification(id);
        appel(jeton, "PUT", "/users/" + id, Json.createObjectBuilder().add("enabled", actif).build());
    }

    public void changerRole(String id, Role role, boolean attribuer) {
        String jeton = autoriserModification(id);
        JsonObject droit = appel(jeton, "GET", "/roles/" + role.name(), null).asJsonObject();
        JsonArray corps = Json.createArrayBuilder().add(Json.createObjectBuilder()
                .add("id", droit.getString("id")).add("name", role.name())).build();
        appel(jeton, attribuer ? "POST" : "DELETE", cheminRoles(id), corps);
    }

    private String autoriserModification(String id) {
        identifiantCompte(id);
        String jeton = jeton();
        JsonObject compte = appel(jeton, "GET", "/users/" + id, null).asJsonObject();
        verifierModification(id, compte, contexte.getCallerPrincipal().getName());
        return jeton;
    }

    static void verifierModification(String id, JsonObject compte, String auteur) {
        verifierCompte(compte);
        if (id.equalsIgnoreCase(auteur) || compte.getString("username").equalsIgnoreCase(auteur)) {
            throw new AdministrationRefusee(403, "Vous ne pouvez pas modifier votre propre compte.");
        }
    }

    private static void verifierCompte(JsonObject compte) {
        if (compte.containsKey("serviceAccountClientId")
                || compte.getString("username").startsWith("service-account-")) {
            throw new AdministrationRefusee(403, "Compte technique protégé.");
        }
    }

    private static String cheminRoles(String id) {
        return "/users/" + id + "/role-mappings/realm";
    }

    static String identifiantCompte(String id) {
        if (id == null || !id.matches("[a-zA-Z0-9][a-zA-Z0-9._:-]{0,254}")) {
            throw new AdministrationRefusee(400, "Identifiant de compte incorrect.");
        }
        return id;
    }

    static String identifiant(String login) {
        if (login == null || !login.matches("[a-zA-Z0-9][a-zA-Z0-9.@_-]{0,127}")
                || login.toLowerCase(Locale.ROOT).startsWith("service-account-")) {
            throw new AdministrationRefusee(400, "Identifiant non valide.");
        }
        return login;
    }

    private String jeton() {
        if (base == null || client == null || client.isBlank() || secret == null || secret.isBlank()
                || !(base.startsWith("https://") || (demo
                && (base.equals("http://keycloak:8080") || base.equals("http://keycloak:8180"))))) {
            throw new AdministrationRefusee(503, "Connexion au service d’identité non configurée.");
        }
        var demande = HttpRequest.newBuilder(URI.create(base + "/realms/municity/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=client_credentials&client_id="
                        + encoder(client) + "&client_secret=" + encoder(secret)));
        return envoyer(demande).asJsonObject().getString("access_token");
    }

    private static String encoder(String valeur) {
        return URLEncoder.encode(valeur, UTF_8);
    }

    private JsonValue appel(String jeton, String methode, String chemin, JsonValue corps) {
        return envoyer(HttpRequest.newBuilder(URI.create(base + ADMIN + chemin))
                .header("Authorization", "Bearer " + jeton)
                .header("Content-Type", "application/json")
                .method(methode, corps == null ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(corps.toString())));
    }

    private JsonValue envoyer(HttpRequest.Builder demande) {
        try {
            var reponse = transport.send(demande.timeout(Duration.ofSeconds(6)).build(),
                    HttpResponse.BodyHandlers.ofString(UTF_8));
            switch (reponse.statusCode()) {
                case 200 -> {
                    try (var lecteur = Json.createReader(new StringReader(reponse.body()))) {
                        return lecteur.readValue();
                    }
                }
                case 201, 204 -> { return JsonValue.NULL; }
                case 400 -> throw new AdministrationRefusee(400, "Données refusées par Keycloak.");
                case 403 -> throw new AdministrationRefusee(403, "Autorisation Keycloak insuffisante.");
                case 404 -> throw new AdministrationRefusee(404, "Compte ou rôle absent de Keycloak.");
                case 409 -> throw new AdministrationRefusee(409, "Cet identifiant existe déjà.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | JsonException e) {
            // Ne pas transmettre les réponses du fournisseur ni les secrets au navigateur.
        }
        throw new AdministrationRefusee(503, "Service d’identité indisponible.");
    }
}
