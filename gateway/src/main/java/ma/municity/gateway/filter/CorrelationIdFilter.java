package ma.municity.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Propage X-Correlation-ID (même règle stricte qu'A06 : 1 à 128 caractères [A-Za-z0-9._:-]),
 * y compris sur les routes inconnues (404), préserve l'en-tête Authorization vers les microservices
 * et écrit un journal JSON sans jamais exposer le jeton, les cookies ni les paramètres de requête.
 */
@Component
public class CorrelationIdFilter implements WebFilter, Ordered {

    public static final String CORRELATION_HEADER = "X-Correlation-ID";
    private static final Pattern VALID_CORRELATION = Pattern.compile("^[A-Za-z0-9._:-]{1,128}$");
    private static final Logger LOG = LoggerFactory.getLogger(CorrelationIdFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long startNs = System.nanoTime();
        String incoming = exchange.getRequest().getHeaders().getFirst(CORRELATION_HEADER);
        String correlationId = (incoming != null && VALID_CORRELATION.matcher(incoming).matches())
                ? incoming
                : UUID.randomUUID().toString();

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .headers(h -> h.set(CORRELATION_HEADER, correlationId))
                .build();
        exchange.getResponse().getHeaders().set(CORRELATION_HEADER, correlationId);

        String method = mutatedRequest.getMethod().name();
        String path = sanitize(mutatedRequest.getPath().value());

        return chain.filter(exchange.mutate().request(mutatedRequest).build())
                .doFinally(signal -> {
                    long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
                    int status = exchange.getResponse().getStatusCode() != null
                            ? exchange.getResponse().getStatusCode().value()
                            : 0;
                    LOG.info("{\"event\":\"gateway_request\",\"method\":\"{}\",\"path\":\"{}\",\"status\":{},\"durationMs\":{},\"correlationId\":\"{}\"}",
                            method, path, status, durationMs, correlationId);
                });
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    private static String sanitize(String input) {
        if (input == null) return "";
        return input.replaceAll("[\\r\\n\"\\\\]", "_");
    }
}
