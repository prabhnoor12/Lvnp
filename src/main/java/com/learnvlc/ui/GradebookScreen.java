package com.learnvlc.ui;

import com.learnvlc.auth.ClassroomService;
import com.learnvlc.data.ClassroomRepository;
import com.learnvlc.model.Classroom;
import com.learnvlc.model.GradebookRow;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.List;

/** Teacher-facing class gradebook summary. */
public final class GradebookScreen extends VBox {
    private final ClassroomService classroomService;
    private final ComboBox<Classroom> classroomSelector = new ComboBox<>();
    private final ListView<GradebookRow> rows = new ListView<>();
    private final Label status = new Label();
    private final Label summary = new Label("Select a classroom to view student progress.");
    private final ComboBox<String> filter = new ComboBox<>();
    private List<GradebookRow> allRows = List.of();

    public GradebookScreen(ClassroomRepository repository, ClassroomService classroomService) {
        this.classroomService = classroomService;
        setPadding(new Insets(24)); setSpacing(14); getStyleClass().add("screen");
        Label heading = new Label("Gradebook"); heading.getStyleClass().add("screen-heading");
        Label help = new Label("Review completion, missing required work, and average scores by student.");
        summary.getStyleClass().add("dashboard-summary");
        classroomSelector.setPromptText("Select classroom"); classroomSelector.setMaxWidth(420);
        classroomSelector.setOnAction(event -> refreshRows());
        Button refresh = new Button("Refresh"); refresh.setOnAction(event -> refreshClasses());
        filter.getItems().addAll("All students", "Needs attention", "Complete");
        filter.getSelectionModel().selectFirst();
        filter.setOnAction(event -> applyFilter());
        Button export = new Button("Export CSV"); export.setOnAction(event -> exportCsv());
        rows.setPlaceholder(new Label("Select a classroom to load its gradebook."));
        rows.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(GradebookRow item, boolean empty) {
                super.updateItem(item, empty); setText(empty || item == null ? null : item.toString());
            }
        });
        getChildren().addAll(heading, help, classroomSelector, filter, refresh, export, summary, rows, status);
        VBox.setVgrow(rows, javafx.scene.layout.Priority.ALWAYS);
        refreshClasses();
    }

    private void refreshClasses() {
        try {
            classroomSelector.getItems().setAll(classroomService.classrooms());
            if (!classroomSelector.getItems().isEmpty()) classroomSelector.getSelectionModel().selectFirst();
            refreshRows();
        } catch (SQLException e) { status.setText("Could not load classrooms: " + e.getMessage()); }
    }

    private void refreshRows() {
        Classroom classroom = classroomSelector.getValue();
        if (classroom == null) { rows.getItems().clear(); return; }
        try {
            allRows = classroomService.gradebook(classroom.id());
            applyFilter();
            summary.setText(allRows.size() + (allRows.size() == 1 ? " student" : " students")
                    + " in " + classroom.name() + ". Select a student row to review their completion details.");
        }
        catch (SQLException e) { status.setText("Could not load gradebook: " + e.getMessage()); }
    }

    private void applyFilter() {
        String selected = filter.getValue();
        rows.getItems().setAll(allRows.stream().filter(row -> switch (selected == null ? "All students" : selected) {
            case "Needs attention" -> row.missing() > 0;
            case "Complete" -> row.totalRequired() > 0 && row.completed() >= row.totalRequired();
            default -> true;
        }).toList());
    }

    private void exportCsv() {
        if (allRows.isEmpty()) { status.setText("Load a classroom with students before exporting."); return; }
        Window window = getScene() == null ? null : getScene().getWindow();
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export gradebook");
        chooser.setInitialFileName("learn-vlc-gradebook.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        File target = chooser.showSaveDialog(window);
        if (target == null) return;
        try {
            StringBuilder csv = new StringBuilder("Student,Completed,Required,Missing,Average score,Assignment summary\n");
            for (GradebookRow row : allRows) {
                csv.append(csv(row.username())).append(',')
                        .append(row.completed()).append(',')
                        .append(row.totalRequired()).append(',')
                        .append(row.missing()).append(',')
                        .append(row.averageScore() == null ? "" : row.averageScore()).append(',')
                        .append(csv(row.assignmentSummary())).append('\n');
            }
            Files.writeString(target.toPath(), csv.toString(), StandardCharsets.UTF_8);
            status.setText("Gradebook exported to " + target.getName() + ".");
        } catch (Exception e) { status.setText("Could not export gradebook: " + e.getMessage()); }
    }

    private static String csv(String value) {
        String safe = value == null ? "" : value.replace("\"", "\"\"");
        return "\"" + safe + "\"";
    }
}
