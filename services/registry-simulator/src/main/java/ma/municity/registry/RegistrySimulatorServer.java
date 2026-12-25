package ma.municity.registry;

import jakarta.xml.ws.Endpoint;

public class RegistrySimulatorServer {

    public static void main(String[] args) {
        String host = System.getenv().getOrDefault("REGISTRY_HOST", "0.0.0.0");
        String port = System.getenv().getOrDefault("REGISTRY_PORT", "8095");
        String url = "http://" + host + ":" + port + "/ws/registry";
        Endpoint.publish(url, new NationalRegistryEndpoint());
        System.out.println("MuniCity NationalRegistry SOAP simulator listening on " + url + "?wsdl");
    }
}

