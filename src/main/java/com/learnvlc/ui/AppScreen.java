package com.learnvlc.ui;

/** Top-level areas of the application. Keeping this list small makes navigation predictable. */
public enum AppScreen {
    LIBRARY("Library"),
    WORKSPACE("Course workspace"),
    CLASSROOM("Classroom"),
    GRADEBOOK("Gradebook"),
    ACTIVITY("Activity"),
    PLAYER("Learn"),
    AUTHORING("Authoring"),
    ANALYTICS("Analytics"),
    SETTINGS("Settings");

    private final String label;

    AppScreen(String label) { this.label = label; }

    public String label() { return label; }
}
