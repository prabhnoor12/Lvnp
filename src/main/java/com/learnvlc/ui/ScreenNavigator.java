package com.learnvlc.ui;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/** Reusable application shell: brand, role-aware sidebar, page header, and content area. */
public final class ScreenNavigator extends BorderPane {
    private final StackPane content = new StackPane();
    private final VBox navigation = new VBox(4);
    private final Map<AppScreen, Node> screens = new EnumMap<>(AppScreen.class);
    private final Map<AppScreen, ToggleButton> buttons = new EnumMap<>(AppScreen.class);
    private final ToggleGroup group = new ToggleGroup();
    private final AppState state;
    private final Label pageTitle = new Label("Learn VLC");
    private final Label userLabel = new Label("Not signed in");
    private final Label roleLabel = new Label("School learning platform");
    private final Consumer<AppScreen> onNavigate;

    public ScreenNavigator(AppState state, Consumer<AppScreen> onNavigate, Runnable onSignOut) {
        this.state = state;
        this.onNavigate = onNavigate;

        Label brand = new Label("Learn VLC");
        brand.getStyleClass().add("app-brand");
        Label tagline = new Label("Learn at your pace");
        tagline.getStyleClass().add("app-tagline");
        VBox identity = new VBox(2, brand, tagline);
        identity.getStyleClass().add("shell-identity");

        navigation.getStyleClass().add("shell-navigation");
        VBox.setVgrow(navigation, Priority.ALWAYS);

        Button signOut = new Button("Sign out");
        signOut.getStyleClass().add("shell-sign-out");
        signOut.setMaxWidth(Double.MAX_VALUE);
        signOut.setOnAction(event -> onSignOut.run());
        VBox account = new VBox(5, userLabel, roleLabel, signOut);
        account.getStyleClass().add("shell-account");

        VBox sidebar = new VBox(24, identity, navigation, account);
        sidebar.setPadding(new Insets(24, 14, 18, 14));
        sidebar.setPrefWidth(224);
        sidebar.setMinWidth(224);
        sidebar.getStyleClass().add("shell-sidebar");
        setLeft(sidebar);

        pageTitle.getStyleClass().add("shell-page-title");
        HBox header = new HBox(pageTitle);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(19, 28, 18, 28));
        header.getStyleClass().add("shell-header");
        setTop(header);
        setCenter(content);

        state.screenProperty().addListener((obs, oldValue, newValue) -> show(newValue));
        setAvailableScreens(EnumSet.of(AppScreen.LIBRARY, AppScreen.PLAYER));
    }

    public void register(AppScreen screen, Node node) {
        screens.put(screen, node);
        if (buttons.containsKey(screen)) buttons.get(screen).setDisable(false);
    }

    public void setUser(String username, String roles) {
        userLabel.setText(username == null || username.isBlank() ? "Not signed in" : username);
        roleLabel.setText(roles == null || roles.isBlank() ? "School learning platform" : roles);
    }

    public void setAvailableScreens(Set<AppScreen> available) {
        navigation.getChildren().clear();
        for (AppScreen screen : AppScreen.values()) {
            if (!available.contains(screen)) continue;
            ToggleButton button = buttons.computeIfAbsent(screen, this::createButton);
            button.setDisable(!screens.containsKey(screen));
            navigation.getChildren().add(button);
        }
        show(state.screenProperty().get());
    }

    private ToggleButton createButton(AppScreen screen) {
        ToggleButton button = new ToggleButton(screen.label());
        button.setToggleGroup(group);
        button.setUserData(screen);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setOnAction(event -> onNavigate.accept(screen));
        return button;
    }

    public void show(AppScreen screen) {
        if (screen == null) return;
        Node node = screens.get(screen);
        if (node != null) content.getChildren().setAll(node);
        pageTitle.setText(screen.label());
        ToggleButton button = buttons.get(screen);
        if (button != null && !button.isDisabled()) button.setSelected(true);
    }
}
