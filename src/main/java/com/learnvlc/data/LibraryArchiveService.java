package com.learnvlc.data;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Exports and restores the complete local learning database as a portable archive. */
public final class LibraryArchiveService {
    private LibraryArchiveService() { }

    public static void exportArchive(Path databaseFile, Path archiveFile) throws IOException {
        if (!Files.isRegularFile(databaseFile)) throw new IOException("Learning database does not exist");
        if (archiveFile.getParent() != null) Files.createDirectories(archiveFile.getParent());
        try (var output = new ZipOutputStream(Files.newOutputStream(archiveFile))) {
            output.putNextEntry(new ZipEntry("learning.db"));
            Files.copy(databaseFile, output);
            output.closeEntry();
            output.putNextEntry(new ZipEntry("README.txt"));
            output.write("Learn VLC library archive. Video files remain at their original paths.\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            output.closeEntry();
        }
    }

    public static void restoreArchive(Path archiveFile, Path databaseFile) throws IOException {
        try (var zip = new ZipFile(archiveFile.toFile())) {
            var entry = zip.getEntry("learning.db");
            if (entry == null) throw new IOException("Archive does not contain learning.db");
            if (entry.isDirectory()) throw new IOException("Archive database entry is invalid");
            if (databaseFile.getParent() != null) Files.createDirectories(databaseFile.getParent());
            try (var input = zip.getInputStream(entry)) { Files.copy(input, databaseFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
        }
    }
}
