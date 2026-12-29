package ma.municity.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static ma.municity.service.ControleFiscal.Etat.*;
import static org.junit.jupiter.api.Assertions.*;

class ControleFiscalTest {
    @Test void contratB02EtSeuilCalculeParLeDoubleB10() throws Exception {
        var serveur = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        String base = "http://127.0.0.1:"+serveur.getAddress().getPort();
        UUID id = UUID.randomUUID();
        LocalDate controle = LocalDate.of(2026,10,8);
        var echeance = new AtomicReference<>(controle.minusMonths(12));
        var mode = new AtomicReference<>("normal");
        serveur.createContext("/token",e -> {
            var body = new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8);
            boolean ok = "POST".equals(e.getRequestMethod()) && body.equals(
                    "grant_type=client_credentials&client_id=core-service-client&client_secret=a%2Bb");
            byte[] json = "{\"access_token\":\"jeton-test\"}".getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(ok ? 200 : 401,json.length);
            e.getResponseBody().write(json);
            e.close();
        });
        serveur.createContext("/api/v1/taxpayers/"+id+"/eligibility",e -> {
            boolean ok = "GET".equals(e.getRequestMethod())
                    && "Bearer jeton-test".equals(e.getRequestHeaders().getFirst("Authorization"))
                    && "test-15".equals(e.getRequestHeaders().getFirst("X-Correlation-ID"));
            boolean eligible = !controle.isAfter(echeance.get().plusMonths(12));
            String raison = eligible ? "CLEAR" : "UNPAID_TAX_NOTICE";
            String resultat = """
                    {"citizenId":"%s","eligible":%s,"reason":"%s","checkedAt":"2026-10-08T10:15:00+01:00"}
                    """.formatted(mode.get().equals("tiers") ? UUID.randomUUID() : id,
                    eligible, mode.get().equals("incoherent") ? "CLEAR" : raison);
            byte[] json = resultat.getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(!ok || mode.get().equals("panne") ? 503 : 200,json.length);
            e.getResponseBody().write(json);
            e.close();
        });
        serveur.start();
        try {
            var client = new ControleFiscal(base+"/token",base,"a+b");
            assertEquals(AUTORISE,client.verifier(id,"test-15"));
            echeance.set(echeance.get().minusDays(1));
            assertEquals(BLOQUE,client.verifier(id,"test-15"));
            for (String m:new String[]{"tiers","incoherent","panne"}) {
                mode.set(m);
                assertEquals(INDISPONIBLE,client.verifier(id,"test-15"));
            }
            mode.set("normal");
            echeance.set(controle);
            assertEquals(AUTORISE,client.verifier(id,"test-15"));
            assertEquals(INDISPONIBLE,new ControleFiscal(null,null,null).verifier(id,"test-15"));
        } finally {
            serveur.stop(0);
        }
    }
}
