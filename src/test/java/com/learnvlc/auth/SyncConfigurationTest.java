package com.learnvlc.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class SyncConfigurationTest {
    @Test
    void buildsVersionedHttpsEndpoints() {
        SyncConfiguration config = SyncConfiguration.fromRuntime("https://school.example/", "token");

        assertEquals("https://school.example/v1/sync/push", config.pushEndpoint().toString());
        assertEquals("https://school.example/v1/sync/pull", config.pullEndpoint().toString());
    }

    @Test
    void rejectsInsecureEndpoints() {
        assertThrows(IllegalArgumentException.class,
                () -> SyncConfiguration.fromRuntime("http://school.example", "token"));
    }

    @Test
    void rejectsInsecureDirectClientEndpoints() {
        assertThrows(IllegalArgumentException.class, () -> new HttpSyncClient(
                java.net.URI.create("http://school.example/push"),
                java.net.URI.create("https://school.example/pull"), () -> "token"));
    }
}
