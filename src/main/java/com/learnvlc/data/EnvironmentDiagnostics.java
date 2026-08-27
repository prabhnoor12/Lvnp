package com.learnvlc.data;

import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Read-only startup checks used by the setup and recovery UI. */
public final class EnvironmentDiagnostics {
    private EnvironmentDiagnostics() { }

    public static List<String> run() {
        List<String> results = new ArrayList<>();
        results.add("Java: " + System.getProperty("java.version"));
        boolean bundled = bundledVlcPresent();
        results.add("VLC: " + (new NativeDiscovery().discover() ? "found" : bundled ? "bundled runtime present" : "not found"));
        Path home = Path.of(System.getProperty("user.home"), ".learn-vlc");
        try {
            Files.createDirectories(home);
            results.add("Data folder: writable");
        } catch (Exception e) { results.add("Data folder: not writable (" + e.getMessage() + ")"); }
        results.add("Database: " + (Files.exists(home.resolve("learning.db")) ? "present" : "will be created on first run"));
        return results;
    }

    private static boolean bundledVlcPresent() {
        try {
            Path location = Path.of(EnvironmentDiagnostics.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI()).getParent().resolve("vlc");
            return Files.isRegularFile(location.resolve("libvlc.dll"));
        } catch (Exception ignored) { return false; }
    }
}
