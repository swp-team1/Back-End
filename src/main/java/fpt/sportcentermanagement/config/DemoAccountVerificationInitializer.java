package fpt.sportcentermanagement.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;

/**
 * Ensures pre-existing demo (@sportcore.vn) and staff accounts remain verified on startup
 * when email OTP verification is enforced on login.
 */
@Component
@Profile("!test & !pgtest")
public class DemoAccountVerificationInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoAccountVerificationInitializer.class);

    private static final String BACKFILL_SQL = """
            UPDATE users
            SET email_verified_at = COALESCE(email_verified_at, created_at, NOW())
            WHERE email_verified_at IS NULL
              AND deleted_at IS NULL
              AND (
                role IN ('MANAGER', 'RECEPTIONIST', 'COACH')
                OR LOWER(email) LIKE '%@sportcore.vn'
              )
            """;

    private final ObjectProvider<DataSource> dataSourceProvider;

    public DemoAccountVerificationInitializer(ObjectProvider<DataSource> dataSourceProvider) {
        this.dataSourceProvider = dataSourceProvider;
    }

    @Override
    public void run(ApplicationArguments args) throws Exception {
        DataSource dataSource = dataSourceProvider.getIfAvailable();
        if (dataSource == null) {
            return;
        }
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metaData = connection.getMetaData();
            try (ResultSet tables = metaData.getTables(null, "public", "users", new String[]{"TABLE"})) {
                if (!tables.next()) {
                    return;
                }
            }
            try (Statement statement = connection.createStatement()) {
                int updated = statement.executeUpdate(BACKFILL_SQL);
                if (updated > 0) {
                    log.info("Backfilled email_verified_at for {} existing demo/staff user(s)", updated);
                }
            }
        }
    }
}
