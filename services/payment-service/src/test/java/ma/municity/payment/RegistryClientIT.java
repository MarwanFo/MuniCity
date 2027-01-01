package ma.municity.payment;

import com.sun.net.httpserver.HttpServer;
import jakarta.xml.ws.Endpoint;
import ma.municity.payment.soap.HouseholdSituation;
import ma.municity.payment.soap.NationalRegistrySoapClient;
import ma.municity.payment.soap.RegistryUnavailableException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests d'intégration du client JAX-WS (B12) :
 * - foyer connu
 * - foyer inconnu
 * - délai dépassé (timeout SOAP)
 */
class RegistryClientIT {

    private static HttpServer mockSoapServer;
    private static String wsdlUrl;

    @BeforeAll
    static void startMockSoapEndpoint() throws Exception {
        int port;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            port = s.getLocalPort();
        }
        mockSoapServer = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
        mockSoapServer.createContext("/ws/registry", exchange -> {
            if ("GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                byte[] wsdl = ("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <definitions xmlns="http://schemas.xmlsoap.org/wsdl/"
                                     xmlns:soap="http://schemas.xmlsoap.org/wsdl/soap/"
                                     xmlns:tns="http://registry.municity.ma/"
                                     xmlns:xsd="http://www.w3.org/2001/XMLSchema"
                                     targetNamespace="http://registry.municity.ma/"
                                     name="NationalRegistryService">
                          <types>
                            <xsd:schema targetNamespace="http://registry.municity.ma/">
                              <xsd:element name="getHouseholdSituation">
                                <xsd:complexType><xsd:sequence><xsd:element name="householdId" type="xsd:string" minOccurs="0"/></xsd:sequence></xsd:complexType>
                              </xsd:element>
                              <xsd:element name="getHouseholdSituationResponse">
                                <xsd:complexType><xsd:sequence><xsd:element name="situation" type="tns:HouseholdSituation" minOccurs="0"/></xsd:sequence></xsd:complexType>
                              </xsd:element>
                              <xsd:complexType name="HouseholdSituation">
                                <xsd:sequence>
                                  <xsd:element name="found" type="xsd:boolean"/>
                                  <xsd:element name="householdId" type="xsd:string" minOccurs="0"/>
                                  <xsd:element name="category" type="xsd:string" minOccurs="0"/>
                                  <xsd:element name="annualIncomeMad" type="xsd:decimal" minOccurs="0"/>
                                  <xsd:element name="dependentsCount" type="xsd:int"/>
                                  <xsd:element name="exemptionEligible" type="xsd:boolean"/>
                                </xsd:sequence>
                              </xsd:complexType>
                            </xsd:schema>
                          </types>
                          <message name="getHouseholdSituation"><part name="parameters" element="tns:getHouseholdSituation"/></message>
                          <message name="getHouseholdSituationResponse"><part name="parameters" element="tns:getHouseholdSituationResponse"/></message>
                          <portType name="NationalRegistryPort">
                            <operation name="getHouseholdSituation">
                              <input message="tns:getHouseholdSituation"/><output message="tns:getHouseholdSituationResponse"/>
                            </operation>
                          </portType>
                          <binding name="NationalRegistryPortBinding" type="tns:NationalRegistryPort">
                            <soap:binding transport="http://schemas.xmlsoap.org/soap/http" style="document"/>
                            <operation name="getHouseholdSituation">
                              <soap:operation soapAction=""/>
                              <input><soap:body use="literal"/></input>
                              <output><soap:body use="literal"/></output>
                            </operation>
                          </binding>
                          <service name="NationalRegistryService">
                            <port name="NationalRegistryPort" binding="tns:NationalRegistryPortBinding">
                              <soap:address location="http://127.0.0.1:%d/ws/registry"/>
                            </port>
                          </service>
                        </definitions>
                        """.formatted(port)).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
                exchange.sendResponseHeaders(200, wsdl.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(wsdl);
                }
                return;
            }

            String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (req.contains("foy-slow")) {
                try {
                    Thread.sleep(1500L);
                } catch (InterruptedException ignored) {
                }
            }
            String respXml;
            if (req.contains("foy-42")) {
                respXml = soapEnvelope(true, "foy-42", "SOCIAL_AID", "18000.00", 3, true);
            } else {
                respXml = soapEnvelope(false, "foy-unknown", "UNKNOWN", "0", 0, false);
            }
            byte[] bytes = respXml.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "text/xml; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        mockSoapServer.start();
        wsdlUrl = "http://127.0.0.1:" + port + "/ws/registry?wsdl";
    }

    @AfterAll
    static void stopMockSoapEndpoint() {
        if (mockSoapServer != null) {
            mockSoapServer.stop(0);
        }
    }

    @Test
    void handlesKnownHouseholdUnknownHouseholdAndTimeout() {
        NationalRegistrySoapClient fastClient = new NationalRegistrySoapClient(wsdlUrl, 1000, 1000);

        HouseholdSituation known = fastClient.fetchHouseholdSituation("foy-42");
        assertTrue(known.isFound());
        assertEquals("foy-42", known.getHouseholdId());
        assertEquals("SOCIAL_AID", known.getCategory());
        assertTrue(known.isExemptionEligible());

        HouseholdSituation unknown = fastClient.fetchHouseholdSituation("foy-unknown");
        assertFalse(unknown.isFound());
        assertEquals("UNKNOWN", unknown.getCategory());
        assertFalse(unknown.isExemptionEligible());

        NationalRegistrySoapClient shortTimeoutClient = new NationalRegistrySoapClient(wsdlUrl, 500, 200);
        assertThrows(RegistryUnavailableException.class,
                () -> shortTimeoutClient.fetchHouseholdSituation("foy-slow"));
    }

    private static String soapEnvelope(boolean found, String id, String cat, String income, int dep, boolean eligible) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <S:Envelope xmlns:S="http://schemas.xmlsoap.org/soap/envelope/">
                  <S:Body>
                    <ns2:getHouseholdSituationResponse xmlns:ns2="http://registry.municity.ma/">
                      <situation>
                        <found>%s</found>
                        <householdId>%s</householdId>
                        <category>%s</category>
                        <annualIncomeMad>%s</annualIncomeMad>
                        <dependentsCount>%d</dependentsCount>
                        <exemptionEligible>%s</exemptionEligible>
                      </situation>
                    </ns2:getHouseholdSituationResponse>
                  </S:Body>
                </S:Envelope>
                """.formatted(found, id, cat, income, dep, eligible);
    }
}

