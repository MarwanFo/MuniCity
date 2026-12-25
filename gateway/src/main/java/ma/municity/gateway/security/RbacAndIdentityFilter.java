package ma.municity.gateway.security;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpRequestDecorator;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Applique le contrôle d'accès par rôle (S-06) et par propriété (S-07) sur /api/v1/**,
 * supprime tout en-tête X-Auth-* forgé par le client et propage l'identité vérifiée.
 */
@Component
public class RbacAndIdentityFilter implements GlobalFilter, Ordered {

    public static final String HEADER_SUB = "X-Auth-Sub";
    public static final String HEADER_CITIZEN_ID = "X-Auth-Citizen-Id";
    public static final String HEADER_ROLES = "X-Auth-Roles";

    private static final Set<String> TAX_STAFF_ROLES = Set.of(
            "ADMIN", "INSTRUCTEUR", "RESPONSABLE_SERVICE", "SERVICE_INTERNE");
    private static final Set<String> PAYMENT_ROLES = Set.of(
            "CITOYEN", "REGISSEUR", "ADMIN", "SERVICE_INTERNE");
    private static final Set<String> ALL_MUNICITY_ROLES = Set.of(
            "ADMIN", "AGENT_GUICHET", "INSTRUCTEUR", "TECHNICIEN_VOIRIE",
            "REGISSEUR", "RESPONSABLE_SERVICE", "CITOYEN", "SERVICE_INTERNE");

    private final ApiErrorWriter errorWriter;

    public RbacAndIdentityFilter(ApiErrorWriter errorWriter) {
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        // Toujours supprimer les en-têtes internes potentiellement forgés par un client externe.
        ServerHttpRequest original = exchange.getRequest();
        String path = original.getPath().value();
        if (!path.startsWith("/api/v1/") && !path.startsWith("/ws/notifications/")) {
            ServerHttpRequest sanitized = withIdentityHeaders(original, null, null, null);
            return chain.filter(exchange.mutate().request(sanitized).build());
        }

        return exchange.getPrincipal()
                .cast(Authentication.class)
                .flatMap(auth -> {
                    if (!(auth instanceof JwtAuthenticationToken jwtAuth)) {
                        return errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                                "Authentification requise.");
                    }

                    Jwt jwt = jwtAuth.getToken();
                    Set<String> roles = jwtAuth.getAuthorities().stream()
                            .map(GrantedAuthority::getAuthority)
                            .map(a -> a.startsWith("ROLE_") ? a.substring(5) : a)
                            .collect(Collectors.toSet());

                    String citizenId = jwt.getClaimAsString("citizenId");
                    if (!isAuthorized(path, original.getMethod(), roles, citizenId)) {
                        return errorWriter.write(exchange, HttpStatus.FORBIDDEN, "FORBIDDEN",
                                "Droits insuffisants pour accéder à cette ressource.");
                    }

                    String sub = jwt.getSubject() != null ? jwt.getSubject() : "";
                    ServerHttpRequest enriched = withIdentityHeaders(
                            original, sub, citizenId, String.join(",", roles));
                    return chain.filter(exchange.mutate().request(enriched).build());
                })
                .switchIfEmpty(errorWriter.write(exchange, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                        "Authentification requise."));
    }

    private static ServerHttpRequest withIdentityHeaders(
            ServerHttpRequest request, String sub, String citizenId, String roles) {
        HttpHeaders cleanHeaders = new HttpHeaders();
        cleanHeaders.putAll(request.getHeaders());
        cleanHeaders.remove(HEADER_SUB);
        cleanHeaders.remove(HEADER_CITIZEN_ID);
        cleanHeaders.remove(HEADER_ROLES);
        if (sub != null) {
            cleanHeaders.set(HEADER_SUB, sub);
        }
        if (citizenId != null && !citizenId.isBlank()) {
            cleanHeaders.set(HEADER_CITIZEN_ID, citizenId);
        }
        if (roles != null) {
            cleanHeaders.set(HEADER_ROLES, roles);
        }
        HttpHeaders readOnly = HttpHeaders.readOnlyHttpHeaders(cleanHeaders);
        return new ServerHttpRequestDecorator(request) {
            @Override
            public HttpHeaders getHeaders() {
                return readOnly;
            }
        };
    }

    private static boolean isAuthorized(String path, HttpMethod method, Set<String> roles, String tokenCitizenId) {
        if (roles.stream().noneMatch(ALL_MUNICITY_ROLES::contains)) {
            return false;
        }

        if (path.startsWith("/api/v1/taxpayers/")) {
            String[] segments = path.split("/");
            // /api/v1/taxpayers/{citizenId}/...
            String targetCitizenId = segments.length > 4 ? segments[4] : "";
            if (roles.stream().anyMatch(TAX_STAFF_ROLES::contains)) {
                return true;
            }
            return roles.contains("CITOYEN")
                    && tokenCitizenId != null
                    && !targetCitizenId.isBlank()
                    && tokenCitizenId.equals(targetCitizenId);
        }

        if (path.startsWith("/api/v1/taxes/")) {
            if (roles.contains("ADMIN") || roles.contains("INSTRUCTEUR")
                    || roles.contains("RESPONSABLE_SERVICE") || roles.contains("REGISSEUR")
                    || roles.contains("SERVICE_INTERNE")) {
                return true;
            }
            return roles.contains("CITOYEN") && HttpMethod.GET.equals(method);
        }

        if (path.startsWith("/api/v1/payments/")) {
            return roles.stream().anyMatch(PAYMENT_ROLES::contains);
        }

        return true;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 50;
    }
}

