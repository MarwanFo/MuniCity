package ma.municity.filter;

import jakarta.enterprise.context.ApplicationScoped;
import java.util.concurrent.atomic.LongAdder;

@ApplicationScoped
public class MesuresHttp {
    private final LongAdder appels = new LongAdder();
    private final LongAdder erreursClient = new LongAdder();
    private final LongAdder erreursServeur = new LongAdder();
    private final LongAdder duree = new LongAdder();

    public void ajouter(int statut, long nanos) {
        appels.increment();
        duree.add(nanos);
        if (statut >= 500) erreursServeur.increment();
        else if (statut >= 400) erreursClient.increment();
    }

    public String prometheus() {
        return """
                # TYPE municity_http_requests_total counter
                municity_http_requests_total %d
                # TYPE municity_http_errors_total counter
                municity_http_errors_total{code="4xx"} %d
                municity_http_errors_total{code="5xx"} %d
                # TYPE municity_http_duration_seconds summary
                municity_http_duration_seconds_count %d
                municity_http_duration_seconds_sum %s
                """.formatted(appels.sum(), erreursClient.sum(), erreursServeur.sum(),
                        appels.sum(), duree.sum() / 1_000_000_000.0);
    }
}
