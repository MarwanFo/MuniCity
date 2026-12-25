package ma.municity.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.config.HttpClientCustomizer;
import org.springframework.context.annotation.Bean;

import java.time.Duration;

@SpringBootApplication
public class GatewayApplication {

    // Docker peut réattribuer l'adresse d'un service avant l'expiration du cache DNS.
    @Bean
    HttpClientCustomizer serviceDnsCache() {
        return client -> client.resolver(spec -> spec.cacheMaxTimeToLive(Duration.ofSeconds(5)));
    }

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}

