package com.fixforward.ai;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest
class FlywayMigrationTests {
    @Autowired
    private Flyway flyway;

    @Test
    void baselineMigrationIsAppliedAndCurrent() {
        MigrationInfo current = flyway.info().current();
        assertNotNull(current, "Flyway must report an applied current migration");
        assertEquals("1", current.getVersion().getVersion());
    }
}
