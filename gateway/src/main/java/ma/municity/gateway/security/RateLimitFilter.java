package ma.municity.gateway.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.security.Principal;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Limitation de débit (S-14) : 100 requêtes par minute et par utilisateur authentifié
 * (ou par IP si non authentifié), indépendamment d'un utilisateur à l'autre.
 */
@Component
public class RateLimitFilter implements WebFilter, Ordered {

    private static final long WINDOW_SECONDS = 60L;

    private final boolean enabled;
    private final int maxRequestsPerMinute;
    private final ApiErrorWriter errorWriter;
    private final ConcurrentHashMap<String, WindowCounter> counters = new ConcurrentHashMap<>();

    public RateLimitFilter(
            @Value("${municity.rate-limit.enabled:true}") boolean enabled,
            @Value("${municity.rate-limit.requests-per-minute:100}") int maxRequestsPerMinute,
            ApiErrorWriter errorWriter) {
        this.enabled = enabled;
        this.maxRequestsPerMinute = maxRequestsPerMinute;
        this.errorWriter = errorWriter;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        if (!enabled || !path.startsWith("/api/v1/")) {
            return chain.filter(exchange);
        }

        return exchange.getPrincipal()
                .map(Principal::getName)
                .filter(name -> !name.isBlank())
                .map(name -> "user:" + name)
                .defaultIfEmpty("ip:" + resolveClientIp(exchange))
                .flatMap(key -> checkQuota(exchange, chain, key));
    }

    private Mono<Void> checkQuota(ServerWebExchange exchange, WebFilterChain chain, String key) {
        long nowEpochSec = Instant.now().getEpochSecond();
        WindowCounter counter = counters.compute(key, (k, existing) -> {
            if (existing == null || nowEpochSec >= existing.windowStartSec + WINDOW_SECONDS) {
                return new WindowCounter(nowEpochSec);
            }
            return existing;
        });

        int count = counter.hits.incrementAndGet();
        long remaining = Math.max(0, maxRequestsPerMinute - count);
        exchange.getResponse().getHeaders().set("X-RateLimit-Limit", String.valueOf(maxRequestsPerMinute));
        exchange.getResponse().getHeaders().set("X-RateLimit-Remaining", String.valueOf(remaining));

        if (count > maxRequestsPerMinute) {
            long retryAfter = Math.max(1L, (counter.windowStartSec + WINDOW_SECONDS) - nowEpochSec);
            exchange.getResponse().getHeaders().set("Retry-After", String.valueOf(retryAfter));
            return errorWriter.write(exchange, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMIT_EXCEEDED",
                    "Limite de 100 requêtes par minute dépassée. Veuillez réessayer.");
        }
        return chain.filter(exchange);
    }

    private static String resolveClientIp(ServerWebExchange exchange) {
        var addr = exchange.getRequest().getRemoteAddress();
        return addr != null && addr.getAddress() != null ? addr.getAddress().getHostAddress() : "unknown";
    }

    @Override
    public int getOrder() {
        // Exécuté après Spring Security (pour disposer de exchange.getPrincipal()).
        return 0;
    }

    private static final class WindowCounter {
        final long windowStartSec;
        final AtomicInteger hits = new AtomicInteger(0);

        WindowCounter(long windowStartSec) {
            this.windowStartSec = windowStartSec;
        }
    }
}
