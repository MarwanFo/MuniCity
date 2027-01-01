package ma.municity.controller;

import com.github.dockerjava.api.model.ExposedPort;
import com.github.dockerjava.api.model.PortBinding;
import com.github.dockerjava.api.model.Ports;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;

import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertTrue;

// Test manuel à lancer explicitement après la construction de l'image du cœur.
class ReservationNavigateur {
    @Test
    void deuxNavigateurs(@TempDir Path dossier) throws Exception {
        Path war = Files.copy(Path.of("target/municity.war"), dossier.resolve("municity.war"));
        try (var archive = FileSystems.newFileSystem(war)) {
            for (Class<?> type : new Class<?>[]{IdentiteGuichetTest.class, IdentiteGuichetTest.Requete.class}) {
                String chemin = type.getName().replace('.', '/') + ".class";
                Files.copy(Path.of("target/test-classes", chemin), archive.getPath("/WEB-INF/classes/" + chemin));
            }
        }
        String motDePasse = UUID.randomUUID().toString();
        try (var reseau = Network.newNetwork();
             var db = new PostgreSQLContainer("postgres:16-alpine");
             var amal = serveur(reseau, war, motDePasse, "test-a");
             var bilal = serveur(reseau, war, motDePasse, "test-b")) {
            db.withNetwork(reseau).withNetworkAliases("db");
            db.withDatabaseName("municity").withUsername("municity").withPassword(motDePasse);
            db.start();
            amal.start();
            try (var connexion = db.createConnection(""); var requete = connexion.createStatement()) {
                requete.execute(Files.readString(Path.of("src/test/resources/fixtures/R__guichet.sql")));
                bilal.start();
                for (var serveur : new GenericContainer<?>[]{amal, bilal}) {
                    var page = serveur.execInContainer("curl", "-fsS", "http://127.0.0.1:8080/municity/rendez-vous");
                    assertTrue(page.getStdout().contains("name=\"creneau\""), page.getStderr());
                }
                System.out.println("Amal  http://127.0.0.1:" + amal.getMappedPort(8080) + "/municity/rendez-vous");
                System.out.println("Bilal http://localhost:" + bilal.getMappedPort(8080) + "/municity/rendez-vous");
                int secondes = Integer.getInteger("demo.secondes", 300);
                System.out.println("Ouvrir les deux pages avant de réserver. Arrêt après " + secondes + " secondes.");
                TimeUnit.SECONDS.sleep(secondes);
            }
        }
    }

    private GenericContainer<?> serveur(Network reseau, Path war, String motDePasse, String sub) {
        return new GenericContainer<>("municity-core:a05")
                .withNetwork(reseau)
                .withEnv("MUNICITY_DB_URL", "jdbc:postgresql://db:5432/municity")
                .withEnv("MUNICITY_DB_USER", "municity")
                .withEnv("MUNICITY_DB_PASSWORD", motDePasse)
                .withEnv("MUNICITY_TEST_SUB", sub)
                .withCopyFileToContainer(MountableFile.forHostPath(war, 0644),
                        "/opt/jboss/wildfly/standalone/deployments/municity.war")
                .withExposedPorts(8080)
                .withCreateContainerCmdModifier(cmd -> cmd.getHostConfig().withPortBindings(
                        new PortBinding(Ports.Binding.bindIp("127.0.0.1"), ExposedPort.tcp(8080))))
                .waitingFor(Wait.forHealthcheck());
    }
}
