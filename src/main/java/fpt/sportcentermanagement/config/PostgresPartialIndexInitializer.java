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
 * Ensures PostgreSQL partial unique indexes not emitted by Hibernate ddl-auto exist on startup.
 */
@Component
@Profile("!test")
public class PostgresPartialIndexInitializer implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PostgresPartialIndexInitializer.class);

    public static final String CREATE_ACTIVE_BOOKING_INDEX_SQL = """
            CREATE UNIQUE INDEX IF NOT EXISTS uq_class_bookings_active_session_member
            ON class_bookings (class_session_id, member_id)
            WHERE status = 'CONFIRMED' AND deleted_at IS NULL
            """;

    private final ObjectProvider<DataSource> dataSourceProvider;

    public PostgresPartialIndexInitializer(ObjectProvider<DataSource> dataSourceProvider) {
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
            if (!"PostgreSQL".equalsIgnoreCase(metaData.getDatabaseProductName())) {
                return;
            }
            try (ResultSet tables = metaData.getTables(null, "public", "class_bookings", new String[]{"TABLE"})) {
                if (!tables.next()) {
                    return;
                }
            }
            try (Statement statement = connection.createStatement()) {
                statement.execute(CREATE_ACTIVE_BOOKING_INDEX_SQL);
            }
            log.debug("Verified partial unique index uq_class_bookings_active_session_member");
        }
    }
}
