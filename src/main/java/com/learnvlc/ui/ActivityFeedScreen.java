package com.learnvlc.ui;

import com.learnvlc.auth.AuthSession;
import com.learnvlc.auth.ClassroomService;
import com.learnvlc.data.ActivityRepository;
import com.learnvlc.model.ActivityEvent;
import com.learnvlc.model.Classroom;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.Map;

/** Filterable team activity feed scoped to the current user's accessible classrooms/courses. */
public final class ActivityFeedScreen extends VBox {
    private final ActivityRepository repository;
    private final ClassroomService classroomService;
    private final AuthSession session;
    private final ComboBox<String> classrooms = new ComboBox<>();
    private final Map<String, String> classroomIds = new HashMap<>();
    private final ComboBox<String> eventTypes = new ComboBox<>();
    private final TextField person = new TextField();
    private final ListView<ActivityEvent> events = new ListView<>();
    private final Label status = new Label();

    public ActivityFeedScreen(ActivityRepository repository, ClassroomService classroomService, AuthSession session) {
        this.repository = repository; this.classroomService = classroomService; this.session = session;
        setPadding(new Insets(24)); setSpacing(12); getStyleClass().add("screen");
        Label heading = new Label("Team activity"); heading.getStyleClass().add("screen-heading");
        classrooms.setPromptText("Filter classroom"); eventTypes.setPromptText("Filter event type"); person.setPromptText("Filter person");
        eventTypes.getItems().addAll("All events", "STUDENT_JOINED", "ASSIGNMENT_CREATED", "ANNOUNCEMENT_POSTED", "FEEDBACK_SUBMITTED", "COURSE_UPDATED", "COURSE_STATUS_CHANGED", "COURSE_ROLLED_BACK", "STUDENT_FALLING_BEHIND");
        eventTypes.getSelectionModel().selectFirst();
        Button refresh = new Button("Refresh"); refresh.setOnAction(event -> refreshEvents());
        HBox filters = new HBox(8, classrooms, person, eventTypes, refresh);
        events.setPlaceholder(new Label("No activity matches the selected filters."));
        events.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(ActivityEvent item, boolean empty) {
                super.updateItem(item, empty); setText(empty || item == null ? null : item.toString());
            }
        });
        getChildren().addAll(heading, new Label("Recent activity from your accessible teams and courses."), filters, events, status);
        VBox.setVgrow(events, javafx.scene.layout.Priority.ALWAYS);
        loadClassrooms(); refreshEvents();
    }

    private void loadClassrooms() {
        try {
            classrooms.getItems().setAll("All classrooms"); classroomIds.clear();
            for (Classroom classroom : classroomService.classrooms()) { classroomIds.put(classroom.name(), classroom.id()); classrooms.getItems().add(classroom.name()); }
            classrooms.getSelectionModel().selectFirst();
        } catch (SQLException e) { status.setText("Could not load classroom filters: " + e.getMessage()); }
    }

    private void refreshEvents() {
        try {
            String selectedClass = classrooms.getValue();
            String selectedType = eventTypes.getValue();
            events.getItems().setAll(repository.events(session.userId(), session.roles().contains(com.learnvlc.auth.Role.ADMIN),
                    session.roles().contains(com.learnvlc.auth.Role.TEACHER),
                    "All classrooms".equals(selectedClass) ? null : classroomIds.get(selectedClass), person.getText(),
                    "All events".equals(selectedType) ? null : selectedType));
        } catch (SQLException e) { status.setText("Could not load activity feed: " + e.getMessage()); }
    }
}
