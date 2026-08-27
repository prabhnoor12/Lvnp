package com.learnvlc.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;

/** Central place for transient status messages and modal errors. */
public final class UiFeedback {
    private final Label status;

    public UiFeedback(Label status) { this.status = status; }

    public void info(String message) { status.setText(message); }

    public void error(String message, Throwable cause) {
        status.setText(message);
        Alert alert = new Alert(Alert.AlertType.ERROR, message + (cause == null ? "" : "\n\n" + cause.getMessage()), ButtonType.OK);
        alert.setTitle("Learn VLC");
        alert.setHeaderText("Something went wrong");
        alert.show();
    }

    public boolean confirm(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, message, ButtonType.OK, ButtonType.CANCEL);
        alert.setTitle(title);
        alert.setHeaderText(null);
        return alert.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }
}
