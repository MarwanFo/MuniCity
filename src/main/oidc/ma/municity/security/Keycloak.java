package ma.municity.security;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Named;
import jakarta.security.enterprise.authentication.mechanism.http.OpenIdAuthenticationMechanismDefinition;
import jakarta.security.enterprise.authentication.mechanism.http.openid.ClaimsDefinition;
import jakarta.security.enterprise.authentication.mechanism.http.openid.LogoutDefinition;

import java.net.URI;
import java.net.URLEncoder;
import static java.nio.charset.StandardCharsets.UTF_8;

@ApplicationScoped
@Named("identiteOidc")
@OpenIdAuthenticationMechanismDefinition(
        providerURI = "${identiteOidc.issuer}",
        clientId = "${identiteOidc.clientId}",
        clientSecret = "${identiteOidc.secret}",
        redirectURI = "${identiteOidc.callback}",
        redirectToOriginalResource = false,
        claimsDefinition = @ClaimsDefinition(callerNameClaim = "sub", callerGroupsClaim = "groups"),
        logout = @LogoutDefinition(notifyProvider = false, redirectURI = "${identiteOidc.sortie}",
                accessTokenExpiry = true, identityTokenExpiry = true),
        useSession = true, useNonce = true, tokenAutoRefresh = false)
public class Keycloak {
    public String getIssuer() {
        String issuer = url("MUNICITY_OIDC_ISSUER");
        if (!issuer.endsWith("/realms/municity")) throw new IllegalStateException("Realm incorrect");
        return issuer;
    }

    public String getClientId() { return variable("MUNICITY_OIDC_CLIENT_ID"); }
    public String getSecret() { return variable("MUNICITY_OIDC_CLIENT_SECRET"); }
    public String getCallback() { return getAccueil() + "connexion"; }
    public String getAccueil() { return url("MUNICITY_PUBLIC_URL") + "/"; }

    // Soteria termine la session locale, Keycloak demande confirmation sans jeton dans l'URL.
    public String getSortie() {
        return getIssuer() + "/protocol/openid-connect/logout?client_id=" + URLEncoder.encode(getClientId(), UTF_8)
                + "&post_logout_redirect_uri=" + URLEncoder.encode(getAccueil(), UTF_8);
    }

    private static String url(String cle) {
        URI uri = URI.create(variable(cle));
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getQuery() != null
                || uri.getFragment() != null || uri.getPath().endsWith("/")
                || !("https".equals(uri.getScheme()) || ("http".equals(uri.getScheme())
                        && "127.0.0.1".equals(uri.getHost())))) {
            throw new IllegalStateException("URL incorrecte pour " + cle);
        }
        return uri.toString();
    }

    private static String variable(String cle) {
        String valeur = System.getenv(cle);
        if (valeur == null || valeur.isBlank()) throw new IllegalStateException("Variable manquante " + cle);
        return valeur;
    }
}
