package ma.municity.config;

import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.postgresql.PostgreSQLContainer;

public class DemoTestSupport {
    public void chargerDeuxFois(PostgreSQLContainer db) {
        var source = new PGSimpleDataSource();
        source.setURL(db.getJdbcUrl());
        source.setUser(db.getUsername());
        source.setPassword(db.getPassword());
        var demo = new DonneesDemo();
        demo.charger(false);
        demo.source = source;
        demo.charger(true);
        demo.charger(true);
    }
}
