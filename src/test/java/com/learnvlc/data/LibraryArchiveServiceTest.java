package com.learnvlc.data;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LibraryArchiveServiceTest {
    @Test void exportsAndRestoresDatabaseArchive() throws Exception {
        var folder = Files.createTempDirectory("learn-vlc-archive-test");
        var source = folder.resolve("source.db");
        var archive = folder.resolve("library.zip");
        var restored = folder.resolve("restored.db");
        Files.writeString(source, "database contents");
        LibraryArchiveService.exportArchive(source, archive);
        LibraryArchiveService.restoreArchive(archive, restored);
        assertEquals("database contents", Files.readString(restored));
        try (var files = Files.walk(folder)) {
            files.sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                try { Files.deleteIfExists(path); } catch (Exception ignored) { }
            });
        }
    }
}
