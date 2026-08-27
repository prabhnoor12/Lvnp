package com.learnvlc.ui;

import com.learnvlc.auth.CourseWorkspaceService;
import com.learnvlc.model.CourseStatus;
import com.learnvlc.model.CourseVersion;
import com.learnvlc.model.WorkspaceCourse;
import com.learnvlc.model.Module;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TextArea;
import javafx.stage.FileChooser;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Team course library with metadata search, lifecycle, ownership, tags, and rollback. */
public final class CourseWorkspaceScreen extends VBox {
    private final CourseWorkspaceService service;
    private final TextField search = new TextField();
    private final TextField tag = new TextField();
    private final ComboBox<String> folders = new ComboBox<>();
    private final Map<String, String> folderIds = new HashMap<>();
    private final ListView<WorkspaceCourse> courses = new ListView<>();
    private final Label status = new Label();

    public CourseWorkspaceScreen(CourseWorkspaceService service) {
        this.service = service;
        setPadding(new Insets(24)); setSpacing(12); getStyleClass().add("screen");
        Label heading = new Label("Course workspace"); heading.getStyleClass().add("screen-heading");
        search.setPromptText("Search courses"); tag.setPromptText("Filter by tag");
        folders.setPromptText("Filter by folder"); folders.setMaxWidth(220);
        Button refresh = new Button("Search"); refresh.setOnAction(event -> refreshCourses());
        Button createFolder = new Button("New folder"); createFolder.setOnAction(event -> createFolder());
        Button moveFolder = new Button("Move to folder"); moveFolder.setOnAction(event -> moveToFolder());
        Button addTag = new Button("Add tag"); addTag.setOnAction(event -> addTag());
        Button statusButton = new Button("Change status"); statusButton.setOnAction(event -> changeStatus());
        Button metadataButton = new Button("Edit metadata"); metadataButton.setOnAction(event -> editMetadata());
        Button moduleButton = new Button("Add module"); moduleButton.setOnAction(event -> addModule());
        Button lessonButton = new Button("Add lesson"); lessonButton.setOnAction(event -> addLesson());
        Button quizButton = new Button("Add quiz question"); quizButton.setOnAction(event -> addQuizQuestion());
        Button practiceButton = new Button("Set practice task"); practiceButton.setOnAction(event -> setPracticeTask());
        Button reviewPracticeButton = new Button("Review submissions"); reviewPracticeButton.setOnAction(event -> reviewPractice());
        Button claim = new Button("Claim ownership"); claim.setOnAction(event -> claimOwnership());
        Button history = new Button("Version history"); history.setOnAction(event -> showVersions());
        HBox filters = new HBox(8, search, tag, folders, refresh, createFolder, moveFolder, addTag, metadataButton, moduleButton, lessonButton, quizButton, practiceButton, reviewPracticeButton, statusButton, claim, history);
        courses.setPlaceholder(new Label("No courses match the current filters."));
        courses.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(WorkspaceCourse item, boolean empty) {
                super.updateItem(item, empty); setText(empty || item == null ? null : item.toString()
                        + (item.folderName() == null ? "" : "  · folder " + item.folderName())
                        + (item.ownerUsername() == null ? "  · unowned" : "  · owner " + item.ownerUsername()));
            }
        });
        getChildren().addAll(heading, new Label("Shared course library: draft → review → approved → published"), filters, courses, status);
        VBox.setVgrow(courses, javafx.scene.layout.Priority.ALWAYS);
        loadFolders(); refreshCourses();
    }

    private void loadFolders() {
        try {
            folders.getItems().setAll("All folders"); folderIds.clear();
            for (String[] folder : service.folders()) { folderIds.put(folder[1], folder[0]); folders.getItems().add(folder[1]); }
            folders.getSelectionModel().selectFirst();
        } catch (SQLException e) { status.setText("Could not load folders: " + e.getMessage()); }
    }

    private void refreshCourses() {
        try {
            String selectedFolder = folders.getValue();
            courses.getItems().setAll(service.courses(search.getText(), "All folders".equals(selectedFolder) ? null : folderIds.get(selectedFolder), tag.getText()));
        } catch (SQLException e) { status.setText("Could not load course workspace: " + e.getMessage()); }
    }

    private WorkspaceCourse selected() {
        WorkspaceCourse selected = courses.getSelectionModel().getSelectedItem();
        if (selected == null) status.setText("Select a course first.");
        return selected;
    }

    private void createFolder() {
        TextInputDialog dialog = new TextInputDialog(); dialog.setTitle("New course folder"); dialog.setHeaderText("Create a shared folder"); dialog.setContentText("Folder name:");
        dialog.showAndWait().ifPresent(name -> { try { service.createFolder(name); loadFolders(); status.setText("Folder created."); } catch (Exception e) { status.setText(e.getMessage()); } });
    }

    private void addTag() {
        WorkspaceCourse course = selected(); if (course == null) return;
        TextInputDialog dialog = new TextInputDialog(); dialog.setTitle("Tag course"); dialog.setHeaderText("Add a searchable tag"); dialog.setContentText("Tag:");
        dialog.showAndWait().ifPresent(value -> { try { service.addTag(course.id(), value); refreshCourses(); } catch (Exception e) { status.setText(e.getMessage()); } });
    }

    private void moveToFolder() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var choices = new java.util.ArrayList<String>();
            choices.add("No folder");
            for (String[] folder : service.folders()) {
                folderIds.put(folder[1], folder[0]);
                choices.add(folder[1]);
            }
            String current = course.folderName() == null ? "No folder" : course.folderName();
            ChoiceDialog<String> dialog = new ChoiceDialog<>(current, choices);
            dialog.setTitle("Move course"); dialog.setHeaderText("Choose a shared folder"); dialog.setContentText("Folder:");
            dialog.showAndWait().ifPresent(value -> {
                try {
                    service.setFolder(course.id(), "No folder".equals(value) ? null : folderIds.get(value));
                    refreshCourses(); status.setText("Course folder updated.");
                } catch (Exception e) { status.setText("Could not move course: " + e.getMessage()); }
            });
        } catch (SQLException e) { status.setText("Could not load folders: " + e.getMessage()); }
    }

    private void changeStatus() {
        WorkspaceCourse course = selected(); if (course == null) return;
        ChoiceDialog<CourseStatus> dialog = new ChoiceDialog<>(course.status(), CourseStatus.values()); dialog.setTitle("Course lifecycle"); dialog.setHeaderText("Choose the next review state"); dialog.setContentText("Status:");
        dialog.showAndWait().ifPresent(value -> { try { service.setStatus(course.id(), value); refreshCourses(); } catch (Exception e) { status.setText(e.getMessage()); } });
    }

    private void editMetadata() {
        WorkspaceCourse course = selected(); if (course == null) return;
        TextInputDialog titleDialog = new TextInputDialog(course.title());
        titleDialog.setTitle("Edit course metadata"); titleDialog.setHeaderText("Update course title"); titleDialog.setContentText("Title:");
        titleDialog.showAndWait().ifPresent(title -> {
            TextInputDialog descriptionDialog = new TextInputDialog(course.description());
            descriptionDialog.setTitle("Edit course metadata"); descriptionDialog.setHeaderText("Update course description"); descriptionDialog.setContentText("Description:");
            descriptionDialog.showAndWait().ifPresent(description -> {
                try { service.updateMetadata(course.id(), title, description); refreshCourses(); status.setText("Course metadata updated and versioned."); }
                catch (Exception e) { status.setText("Could not update course metadata: " + e.getMessage()); }
            });
        });
    }

    private void addModule() {
        WorkspaceCourse course = selected(); if (course == null) return;
        TextInputDialog dialog = new TextInputDialog();
        dialog.setTitle("Add module"); dialog.setHeaderText("Add a module to " + course.title()); dialog.setContentText("Module title:");
        dialog.showAndWait().ifPresent(title -> {
            try {
                int order = service.modules(course.id()).size() + 1;
                service.createModule(course.id(), title, order);
                status.setText("Module added.");
            } catch (Exception e) { status.setText("Could not add module: " + e.getMessage()); }
        });
    }

    private void addLesson() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var modules = service.modules(course.id());
            if (modules.isEmpty()) { status.setText("Add a module before adding a lesson."); return; }
            ChoiceDialog<Module> moduleDialog = new ChoiceDialog<>(modules.getFirst(), modules);
            moduleDialog.setTitle("Add lesson"); moduleDialog.setHeaderText("Choose a module"); moduleDialog.setContentText("Module:");
            moduleDialog.showAndWait().ifPresent(module -> {
                TextInputDialog titleDialog = new TextInputDialog();
                titleDialog.setTitle("Add lesson"); titleDialog.setHeaderText("Name the lesson"); titleDialog.setContentText("Lesson title:");
                titleDialog.showAndWait().ifPresent(title -> {
                    FileChooser chooser = new FileChooser(); chooser.setTitle("Choose lesson video");
                    chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Video files", "*.mp4", "*.mkv", "*.avi", "*.mov", "*.webm"));
                    var file = chooser.showOpenDialog(getScene() == null ? null : getScene().getWindow());
                    if (file == null) return;
                    try {
                        int order = service.lessons(module.id()).size() + 1;
                        service.createLesson(module.id(), title, file.getAbsolutePath(), order);
                        status.setText("Lesson added to " + module.title() + ".");
                    } catch (Exception e) { status.setText("Could not add lesson: " + e.getMessage()); }
                });
            });
        } catch (Exception e) { status.setText("Could not load modules: " + e.getMessage()); }
    }

    private void addQuizQuestion() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var modules = service.modules(course.id());
            var lessons = new java.util.ArrayList<com.learnvlc.model.Lesson>();
            for (Module module : modules) lessons.addAll(service.lessons(module.id()));
            if (lessons.isEmpty()) { status.setText("Add a lesson before adding a quiz question."); return; }
            ChoiceDialog<com.learnvlc.model.Lesson> lessonDialog = new ChoiceDialog<>(lessons.getFirst(), lessons);
            lessonDialog.setTitle("Add quiz question"); lessonDialog.setHeaderText("Choose a lesson"); lessonDialog.setContentText("Lesson:");
            lessonDialog.showAndWait().ifPresent(lesson -> {
                TextInputDialog promptDialog = new TextInputDialog();
                promptDialog.setTitle("Add quiz question"); promptDialog.setHeaderText("Write the question"); promptDialog.setContentText("Prompt:");
                promptDialog.showAndWait().ifPresent(prompt -> askQuizOptions(lesson, prompt));
            });
        } catch (Exception e) { status.setText("Could not load lessons: " + e.getMessage()); }
    }

    private void askQuizOptions(com.learnvlc.model.Lesson lesson, String prompt) {
        TextInputDialog first = new TextInputDialog(); first.setTitle("Quiz options"); first.setHeaderText("Option 1 of 3"); first.setContentText("Option:");
        first.showAndWait().ifPresent(a -> {
            TextInputDialog second = new TextInputDialog(); second.setTitle("Quiz options"); second.setHeaderText("Option 2 of 3"); second.setContentText("Option:");
            second.showAndWait().ifPresent(b -> {
                TextInputDialog third = new TextInputDialog(); third.setTitle("Quiz options"); third.setHeaderText("Option 3 of 3"); third.setContentText("Option:");
                third.showAndWait().ifPresent(c -> {
                    ChoiceDialog<String> correct = new ChoiceDialog<>(a, a, b, c);
                    correct.setTitle("Quiz answer"); correct.setHeaderText("Choose the correct answer"); correct.setContentText("Correct option:");
                    correct.showAndWait().ifPresent(answer -> {
                        try {
                            service.addQuizQuestion(lesson.id(), 0, prompt, List.of(a, b, c), List.of(a, b, c).indexOf(answer));
                            status.setText("Quiz question added to " + lesson.title() + ".");
                        } catch (Exception e) { status.setText("Could not add quiz question: " + e.getMessage()); }
                    });
                });
            });
        });
    }

    private void setPracticeTask() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var lessons = new java.util.ArrayList<com.learnvlc.model.Lesson>();
            for (Module module : service.modules(course.id())) lessons.addAll(service.lessons(module.id()));
            if (lessons.isEmpty()) { status.setText("Add a lesson before setting a practice task."); return; }
            ChoiceDialog<com.learnvlc.model.Lesson> lessonDialog = new ChoiceDialog<>(lessons.getFirst(), lessons); lessonDialog.setTitle("Set practice task"); lessonDialog.setHeaderText("Choose a lesson"); lessonDialog.setContentText("Lesson:");
            lessonDialog.showAndWait().ifPresent(lesson -> { TextInputDialog prompt = new TextInputDialog(); prompt.setTitle("Practice task"); prompt.setHeaderText("What should students create, solve, or demonstrate?"); prompt.setContentText("Task:"); prompt.showAndWait().ifPresent(value -> { try { service.setPracticePrompt(lesson.id(), value); status.setText("Practice task saved for " + lesson.title() + "."); } catch (Exception e) { status.setText("Could not save practice task: " + e.getMessage()); } }); });
        } catch (Exception e) { status.setText("Could not load lessons: " + e.getMessage()); }
    }

    private void reviewPractice() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var lessons = new java.util.ArrayList<com.learnvlc.model.Lesson>();
            for (Module module : service.modules(course.id())) lessons.addAll(service.lessons(module.id()));
            if (lessons.isEmpty()) { status.setText("Add a lesson before reviewing practice."); return; }
            ChoiceDialog<com.learnvlc.model.Lesson> lessonDialog = new ChoiceDialog<>(lessons.getFirst(), lessons); lessonDialog.setTitle("Review practice"); lessonDialog.setHeaderText("Choose a lesson"); lessonDialog.setContentText("Lesson:");
            lessonDialog.showAndWait().ifPresent(lesson -> { try {
                var submissions = service.practiceSubmissions(lesson.id());
                if (submissions.isEmpty()) { status.setText("No student submissions yet."); return; }
                ChoiceDialog<com.learnvlc.model.PracticeSubmission> submissionDialog = new ChoiceDialog<>(submissions.getFirst(), submissions); submissionDialog.setTitle("Review submission"); submissionDialog.setHeaderText("Select a student's response"); submissionDialog.setContentText("Submission:");
                submissionDialog.showAndWait().ifPresent(submission -> {
                    TextArea feedback = new TextArea(submission.feedback() == null ? "" : submission.feedback()); feedback.setPromptText("Write specific, actionable feedback..."); feedback.setWrapText(true); feedback.setPrefRowCount(6);
                    TextField score = new TextField(submission.score() == null ? "" : String.valueOf(submission.score())); score.setPromptText("Optional score 0-100");
                    Alert review = new Alert(Alert.AlertType.CONFIRMATION); review.setTitle("Give feedback"); review.setHeaderText("Response from " + submission.userId()); review.setContentText("Student response:\n\n" + submission.response()); review.getDialogPane().setExpandableContent(new VBox(8, new Label("Feedback"), feedback, new Label("Score"), score));
                    review.showAndWait().ifPresent(result -> { if (result != ButtonType.OK) return; try { Integer value = score.getText().isBlank() ? null : Integer.valueOf(score.getText().trim()); service.savePracticeFeedback(lesson.id(), submission.userId(), feedback.getText(), value); status.setText("Feedback returned to " + submission.userId() + "."); } catch (Exception e) { status.setText("Could not save feedback: " + e.getMessage()); } });
                });
            } catch (Exception e) { status.setText("Could not load submissions: " + e.getMessage()); } });
        } catch (Exception e) { status.setText("Could not load lessons: " + e.getMessage()); }
    }

    private void claimOwnership() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try { service.claimOwnership(course.id()); refreshCourses(); status.setText("Course ownership claimed."); } catch (Exception e) { status.setText(e.getMessage()); }
    }

    private void showVersions() {
        WorkspaceCourse course = selected(); if (course == null) return;
        try {
            var versions = service.versions(course.id());
            if (versions.isEmpty()) { status.setText("No saved versions yet. Change the course lifecycle or folder to create one."); return; }
            ChoiceDialog<CourseVersion> dialog = new ChoiceDialog<>(versions.getFirst(), versions); dialog.setTitle("Version history"); dialog.setHeaderText("Select a version to roll back"); dialog.setContentText("Version:");
            dialog.showAndWait().ifPresent(version -> {
                Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                        "Roll back this course to version " + version.versionNumber() + "? The current metadata will be saved as a new version.",
                        ButtonType.CANCEL, ButtonType.OK);
                confirmation.setTitle("Confirm rollback");
                confirmation.setHeaderText("Rollback course version");
                if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
                try { service.rollback(version.id()); refreshCourses(); status.setText("Rolled back to version " + version.versionNumber() + "."); }
                catch (Exception e) { status.setText("Could not roll back: " + e.getMessage()); }
            });
        } catch (SQLException e) { status.setText("Could not load versions: " + e.getMessage()); }
    }
}
