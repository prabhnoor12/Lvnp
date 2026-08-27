package com.learnvlc.server;

import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import static org.junit.jupiter.api.Assertions.*;

class ServerDatabaseTest {
    @Test void bootstrapStoresOnlyTokenHashAndCreatesTenantUser() throws Exception {
        var file = Files.createTempDirectory("learn-vlc-server").resolve("server.db");
        try (var database = new ServerDatabase(file)) {
            database.bootstrap("secret-token", "school-a", "admin-a");
            try (var rows = database.connection().createStatement().executeQuery("SELECT tenant_id, user_id, token_hash FROM api_tokens")) {
                assertTrue(rows.next());
                assertEquals("school-a", rows.getString(1));
                assertEquals("admin-a", rows.getString(2));
                assertNotEquals("secret-token", rows.getString(3));
                assertEquals(ServerDatabase.hash("secret-token"), rows.getString(3));
            }
        }
    }
}
