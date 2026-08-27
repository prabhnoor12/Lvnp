package com.learnvlc.ui;

import java.util.prefs.Preferences;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;

/** Small first-run orientation; it can later become a richer guided setup flow. */
public final class FirstRunOnboarding {
    private static final String SEEN_KEY = "onboarding-seen-v1";
    private final Preferences preferences;

    public FirstRunOnboarding(Class<?> owner) { preferences = Preferences.userNodeForPackage(owner); }

    public void showIfNeeded() {
        if (preferences.getBoolean(SEEN_KEY, false)) return;
        Alert dialog = new Alert(Alert.AlertType.INFORMATION, "Import a course folder, select a lesson, and press Play.\n\nYour progress, notes, and quizzes are saved on this device.", ButtonType.OK);
        dialog.setTitle("Welcome to Learn VLC");
        dialog.setHeaderText("Start learning offline");
        dialog.showAndWait();
        preferences.putBoolean(SEEN_KEY, true);
    }
}
