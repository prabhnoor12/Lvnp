package com.learnvlc.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;

/** Creates recoverable database snapshots before the database is opened. */
public final class DatabaseBackupService {
    private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private DatabaseBackupService() { }

    public static void backup(Path databaseFile) throws IOException {
        if (!Files.exists(databaseFile)) return;
        Path backupDirectory = databaseFile.getParent().resolve("backups");
        Files.createDirectories(backupDirectory);
        Path backup = backupDirectory.resolve("learning-" + LocalDateTime.now().format(FORMAT) + ".db");
        Files.copy(databaseFile, backup, StandardCopyOption.COPY_ATTRIBUTES);
        try (var files = Files.list(backupDirectory)) {
            files.filter(path -> path.getFileName().toString().endsWith(".db"))
                    .sorted(Comparator.comparing(Path::toString).reversed())
                    .skip(10)
                    .forEach(path -> { try { Files.deleteIfExists(path); } catch (IOException ignored) { } });
        }
    }

    public static void restore(Path backupFile, Path databaseFile) throws IOException {
        if (!Files.isRegularFile(backupFile)) throw new IOException("Backup file does not exist");
        Files.createDirectories(databaseFile.getParent());
        Files.copy(backupFile, databaseFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
    }
}
