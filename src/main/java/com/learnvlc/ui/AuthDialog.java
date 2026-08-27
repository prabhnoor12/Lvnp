package com.learnvlc.ui;

import com.learnvlc.auth.AuthService;
import com.learnvlc.auth.AuthSession;
import com.learnvlc.auth.OidcDesktopLogin;

import javafx.geometry.Insets;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.ComboBox;
import javafx.scene.layout.GridPane;
import javafx.stage.Stage;

import java.sql.SQLException;
import java.util.Optional;

/** Modal local-login flow. It does not retain password text after each attempt. */
public final class AuthDialog {
    private AuthDialog() { }

    public static boolean bootstrapAdmin(Stage owner, AuthService authService) {
        while (true) {
            TextField username = new TextField();
            PasswordField password = new PasswordField();
            PasswordField confirm = new PasswordField();
            Dialog<ButtonType> dialog = dialog(owner, "Create administrator", "Create the first local administrator account.", username, password, confirm, true);
            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isEmpty() || result.get().getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) return false;
            char[] secret = password.getText().toCharArray();
            try {
                if (!java.util.Arrays.equals(secret, confirm.getText().toCharArray())) throw new IllegalArgumentException("Passwords do not match.");
                authService.createInitialAdmin(username.getText(), secret);
                return true;
            } catch (Exception e) { error(e.getMessage()); }
            finally { java.util.Arrays.fill(secret, '\0'); }
            password.clear(); confirm.clear();
        }
    }

    public static Optional<AuthSession> login(Stage owner, AuthService authService) {
        while (true) {
            TextField username = new TextField();
            PasswordField password = new PasswordField();
            Dialog<ButtonType> dialog = dialog(owner, "Sign in", "Sign in to Learn VLC.", username, password, null, false);
            ButtonType google = new ButtonType("Continue with Google", ButtonBar.ButtonData.APPLY);
            ButtonType entra = new ButtonType("Continue with Microsoft", ButtonBar.ButtonData.APPLY);
            dialog.getDialogPane().getButtonTypes().addAll(google, entra);
            Optional<ButtonType> result = dialog.showAndWait();
            if (result.isEmpty() || result.get().getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) return Optional.empty();
            if (result.get() == google || result.get() == entra) {
                try {
                    String endpoint = System.getenv("LEARN_VLC_SYNC_ENDPOINT");
                    return OidcDesktopLogin.login(owner, result.get() == google ? "google" : "entra", endpoint);
                } catch (Exception e) { error(e.getMessage()); continue; }
            }
            char[] secret = password.getText().toCharArray();
            password.clear();
            try {
                Optional<AuthSession> session = authService.login(username.getText(), secret);
                java.util.Arrays.fill(secret, '\0');
                if (session.isPresent()) return session;
                error("Invalid credentials, disabled account, or temporary lockout.");
            } catch (SQLException e) { java.util.Arrays.fill(secret, '\0'); error("Authentication storage is unavailable."); }
        }
    }

    public static boolean createUser(Stage owner, AuthService authService) {
        TextField username = new TextField();
        PasswordField password = new PasswordField();
        ComboBox<com.learnvlc.auth.Role> role = new ComboBox<>();
        role.getItems().addAll(com.learnvlc.auth.Role.STUDENT, com.learnvlc.auth.Role.TEACHER, com.learnvlc.auth.Role.ADMIN);
        role.getSelectionModel().select(com.learnvlc.auth.Role.STUDENT);
        Dialog<ButtonType> dialog = dialog(owner, "Create user", "Add a local Learn VLC account.", username, password, null, false);
        GridPane fields = (GridPane) dialog.getDialogPane().getContent();
        fields.add(new Label("Role"), 0, 2); fields.add(role, 1, 2);
        if (dialog.showAndWait().orElse(ButtonType.CANCEL).getButtonData() == ButtonBar.ButtonData.CANCEL_CLOSE) return false;
        char[] secret = password.getText().toCharArray();
        try { authService.createUser(username.getText(), secret, role.getValue()); return true; }
        catch (Exception e) { error(e.getMessage()); return false; }
        finally { java.util.Arrays.fill(secret, '\0'); password.clear(); }
    }

    private static Dialog<ButtonType> dialog(Stage owner, String title, String description, TextField username,
                                             PasswordField password, PasswordField confirm, boolean bootstrap) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.initOwner(owner);
        dialog.setTitle(title);
        dialog.setHeaderText(description);
        ButtonType submit = new ButtonType(bootstrap ? "Create administrator" : "Sign in", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(submit, ButtonType.CANCEL);
        GridPane fields = new GridPane(); fields.setHgap(10); fields.setVgap(10); fields.setPadding(new Insets(12));
        fields.add(new Label("Username"), 0, 0); fields.add(username, 1, 0);
        fields.add(new Label("Password"), 0, 1); fields.add(password, 1, 1);
        if (confirm != null) { fields.add(new Label("Confirm"), 0, 2); fields.add(confirm, 1, 2); }
        dialog.getDialogPane().setContent(fields);
        dialog.setResizable(false);
        return dialog;
    }

    private static void error(String message) {
        new Alert(Alert.AlertType.ERROR, message == null ? "Authentication failed." : message, ButtonType.OK).showAndWait();
    }
}
