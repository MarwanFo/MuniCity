package ma.municity.payment.soap;

import jakarta.xml.ws.BindingProvider;
import jakarta.xml.ws.Service;
import jakarta.xml.ws.WebServiceException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.xml.namespace.QName;
import java.net.URI;
import java.util.Map;

/**
 * Client JAX-WS vers le service SOAP « Registre national » (F-23 / B12).
 * Applique des délais bornés de connexion et de lecture sur le BindingProvider.
 */
@Component
public class NationalRegistrySoapClient {

    private static final QName SERVICE_QNAME = new QName("http://registry.municity.ma/", "NationalRegistryService");
    private static final QName PORT_QNAME = new QName("http://registry.municity.ma/", "NationalRegistryPort");

    private final String wsdlUrl;
    private final int connectTimeoutMs;
    private final int receiveTimeoutMs;

    public NationalRegistrySoapClient(
            @Value("${municity.registry.wsdl-url}") String wsdlUrl,
            @Value("${municity.registry.connect-timeout-ms:2000}") int connectTimeoutMs,
            @Value("${municity.registry.receive-timeout-ms:2000}") int receiveTimeoutMs) {
        this.wsdlUrl = wsdlUrl;
        this.connectTimeoutMs = connectTimeoutMs;
        this.receiveTimeoutMs = receiveTimeoutMs;
    }

    public HouseholdSituation fetchHouseholdSituation(String householdId) {
        try {
            Service service = Service.create(URI.create(wsdlUrl).toURL(), SERVICE_QNAME);
            NationalRegistryPort port = service.getPort(PORT_QNAME, NationalRegistryPort.class);

            Map<String, Object> ctx = ((BindingProvider) port).getRequestContext();
            ctx.put("jakarta.xml.ws.client.connectionTimeout", connectTimeoutMs);
            ctx.put("jakarta.xml.ws.client.receiveTimeout", receiveTimeoutMs);
            ctx.put("com.sun.xml.ws.connect.timeout", connectTimeoutMs);
            ctx.put("com.sun.xml.ws.request.timeout", receiveTimeoutMs);

            return port.getHouseholdSituation(householdId);
        } catch (WebServiceException ex) {
            throw new RegistryUnavailableException("Registre national SOAP indisponible ou délai dépassé", ex);
        } catch (Exception ex) {
            throw new RegistryUnavailableException("Erreur d'appel SOAP Registre national", ex);
        }
    }
}

