package ma.municity.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.json.Json;
import jakarta.json.JsonStructure;
import java.io.StringReader;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@ApplicationScoped
public class ClientPasserelle {

    private static final Duration DELAI = Duration.ofSeconds(3);
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(DELAI).build();
    private final String tokenUrl;
    private final String gateway;
    private final String secret;

    public ClientPasserelle() {
        this(System.getenv("MUNICITY_TOKEN_URL"), System.getenv("MUNICITY_GATEWAY_URL"),
                System.getenv("MUNICITY_CORE_CLIENT_SECRET"));
    }

    ClientPasserelle(String tokenUrl, String gateway, String secret) {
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

    private JsonStructure lire(HttpRequest requete) throws java.io.IOException, InterruptedException {
        var reponse = client.send(requete,HttpResponse.BodyHandlers.ofString());
        if (reponse.statusCode()!=200) throw new java.io.IOException("Contrôle indisponible");
        try (var lecteur = Json.createReader(new StringReader(reponse.body()))) {
            return lecteur.read();
        }
    }

    public JsonStructure consulter(String chemin, String correlation) throws java.io.IOException, InterruptedException {
        if (secret==null || secret.isBlank() || tokenUrl==null || gateway==null)
            throw new java.io.IOException("Passerelle non configurée");
        String formulaire = "grant_type=client_credentials&client_id=core-service-client&client_secret="
                + URLEncoder.encode(secret,StandardCharsets.UTF_8);
        String token = lire(requete(tokenUrl,correlation)
                .header("Content-Type","application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formulaire)).build()).asJsonObject().getString("access_token");
        if (token.isBlank()) throw new java.io.IOException("Jeton absent");
        return lire(requete(gateway + "/api/v1/" + chemin,correlation)
                .header("Authorization","Bearer "+token).GET().build());
    }
}
