package com.spring.app;

import com.spring.app.repository.BookRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards db/schema.sql and db/data.sql against drifting from the entities.
 *
 * <p>Builds the schema from the scripts alone and lets Hibernate {@code validate} it, as the prod
 * profile does: if an entity gains a column the script lacks, this context fails to start. Runs on
 * the H2 test database in PostgreSQL mode, so it checks shape, not every Postgres type detail.
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:schemasql;DB_CLOSE_DELAY=-1;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.hibernate.ddl-auto=validate",
        "spring.sql.init.mode=always",
        "spring.sql.init.schema-locations=classpath:db/schema.sql",
        "spring.sql.init.data-locations=classpath:db/data.sql"
})
class SchemaSqlValidationTest {

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void schemaMatchesEntitiesAndSampleDataLoads() {
        assertThat(bookRepository.count()).isEqualTo(8);
    }

    @Test
    void dataScriptIsIdempotent() {
        jdbcTemplate.execute(new String(readScript(), java.nio.charset.StandardCharsets.UTF_8));
        assertThat(bookRepository.count()).isEqualTo(8);
    }

    private static byte[] readScript() {
        try (var in = SchemaSqlValidationTest.class.getResourceAsStream("/db/data.sql")) {
            return in.readAllBytes();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
