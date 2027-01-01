package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V4__UniquePaidReference extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws java.sql.SQLException {
        var connection = context.getConnection();
        // H2 has no partial indexes. Its generated column excludes non-paid rows.
        try (var statement = connection.createStatement()) {
            if ("H2".equals(connection.getMetaData().getDatabaseProductName())) {
                statement.execute("ALTER TABLE payment_transaction ADD paid_reference VARCHAR(128) "
                        + "GENERATED ALWAYS AS (CASE WHEN status = 'PAID' THEN reference_id END)");
                statement.execute("CREATE UNIQUE INDEX uq_paid_reference ON payment_transaction(paid_reference)");
            } else {
                statement.execute("CREATE UNIQUE INDEX uq_paid_reference ON payment_transaction(reference_id) "
                        + "WHERE status = 'PAID'");
            }
        }
    }
}
