package com.fixforward.ai;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DataAccessException;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.assertThrows;
import org.springframework.boot.test.context.SpringBootTest;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
@SpringBootTest
class FlywayMigrationTests {
    @Autowired private Flyway flyway;
    @Autowired private JdbcTemplate jdbc;
    @Test void latestMigrationIsAppliedAndCurrent(){
        MigrationInfo current=flyway.info().current();
        assertNotNull(current,"Flyway must report an applied current migration");
        assertEquals("12",current.getVersion().getVersion());
    }
}
