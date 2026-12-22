package ma.municity.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.Json;
import jakarta.json.JsonObject;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

@ApplicationScoped
public class ControleFiscal {
    public enum Etat { AUTORISE, BLOQUE, INDISPONIBLE }

    private static final Duration DELAI = Duration.ofSeconds(3);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(DELAI).build();
    private final String tokenUrl;
    private final String gateway;
    private final String secret;

    public ControleFiscal() {
        this(System.getenv("MUNICITY_TOKEN_URL"), System.getenv("MUNICITY_GATEWAY_URL"),
                System.getenv("MUNICITY_CORE_CLIENT_SECRET"));
    }

    ControleFiscal(String tokenUrl, String gateway, String secret) {
        this.tokenUrl = tokenUrl;
        this.gateway = gateway;
        this.secret = secret;
    }

    private HttpRequest.Builder requete(String url, String correlation) {
        URI uri = URI.create(url);
        if (uri.getHost()==null || !("https".equals(uri.getScheme())
                || ("http".equals(uri.getScheme()) && "127.0.0.1".equals(uri.getHost()))))
            throw new IllegalArgumentException("HTTPS requis");
        return HttpRequest.newBuilder(uri).timeout(DELAI).header("Accept","application/json")
                .header("X-Correlation-ID",correlation);
    }

    private JsonObject lire(HttpRequest requete) throws java.io.IOException, InterruptedException {
        var reponse = client.send(requete,HttpResponse.BodyHandlers.ofString());
        if (reponse.statusCode()!=200) throw new java.io.IOException("Contrôle indisponible");
        try (var lecteur = Json.createReader(new StringReader(reponse.body()))) {
            return lecteur.readObject();
        }
    }

    public Etat verifier(UUID citoyen, String correlation) {
        if (secret==null || secret.isBlank() || tokenUrl==null || gateway==null) return Etat.INDISPONIBLE;
        try {
            String formulaire = "grant_type=client_credentials&client_id=core-service-client&client_secret="
                    + URLEncoder.encode(secret,StandardCharsets.UTF_8);
            String token = lire(requete(tokenUrl,correlation)
                    .header("Content-Type","application/x-www-form-urlencoded")
                    .POST(HttpRequest.BodyPublishers.ofString(formulaire)).build()).getString("access_token");
            if (token.isBlank()) return Etat.INDISPONIBLE;
            var resultat = lire(requete(gateway + "/api/v1/taxpayers/" + citoyen + "/eligibility",correlation)
                    .header("Authorization","Bearer "+token).GET().build());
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
