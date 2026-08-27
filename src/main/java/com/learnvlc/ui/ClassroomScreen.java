package com.learnvlc.ui;

import com.learnvlc.auth.AuthSession;
import com.learnvlc.auth.AuthorizationService;
import com.learnvlc.auth.ClassroomService;
import com.learnvlc.auth.Permission;
import com.learnvlc.data.ClassroomRepository;
import com.learnvlc.data.CourseLibraryRepository;
import com.learnvlc.model.Classroom;
import com.learnvlc.model.ClassroomAssignment;
import com.learnvlc.model.Course;
import com.learnvlc.model.ClassroomStudent;
import com.learnvlc.model.ClassroomAnnouncement;
import com.learnvlc.model.ClassroomMember;
import com.learnvlc.model.ClassroomRole;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/** First classroom slice: classes, enrollment codes, and course assignments. */
public final class ClassroomScreen extends BorderPane {
    private static final DateTimeFormatter CLASSROOM_DATE = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH)
            .withZone(ZoneId.systemDefault());
    private final ClassroomService classroomService;
    private final CourseLibraryRepository courseRepository;
    private final AuthSession session;
    private final AuthorizationService authorization;
    private final ListView<Classroom> classrooms = new ListView<>();
    private final ListView<ClassroomAssignment> assignments = new ListView<>();
    private final ListView<ClassroomAnnouncement> announcements = new ListView<>();
    private final ListView<ClassroomMember> teamMembers = new ListView<>();
    private final ComboBox<Course> courseSelector = new ComboBox<>();
    private final Label status = new Label();
    private final Label classroomSummary = new Label();
    private final Set<String> completedAssignmentIds = new HashSet<>();
    private final ComboBox<ClassroomStudent> studentSelector = new ComboBox<>();
    private final TextField scoreField = new TextField();
    private final TextArea feedbackField = new TextArea();
    private final Label feedbackSummary = new Label();
    private final Consumer<String> openCourse;

    public ClassroomScreen(ClassroomRepository classroomRepository, CourseLibraryRepository courseRepository,
                           AuthSession session, AuthorizationService authorization, Consumer<String> openCourse) {
        this.classroomService = new ClassroomService(classroomRepository, authorization, session);
        this.courseRepository = courseRepository;
        this.session = session;
        this.authorization = authorization;
        this.openCourse = openCourse;
        build();
        refresh();
    }

    private void build() {
        setPadding(new Insets(24));
        Label heading = new Label("Classroom"); heading.getStyleClass().add("screen-heading");
        Label explanation = new Label(authorization.allowed(Permission.AUTHOR_COURSES)
                ? "Create classes, share join codes, and assign courses to students."
                : "Join your classes and see the learning assigned by your teacher.");
        Button refresh = new Button("Refresh"); refresh.setOnAction(event -> refresh());
        FlowPane actions = new FlowPane(8, 8, refresh);
        actions.setPrefWrapLength(980);
        actions.setMaxWidth(Double.MAX_VALUE);
        if (authorization.allowed(Permission.AUTHOR_COURSES)) {
            courseSelector.setPromptText("Course for new class");
            courseSelector.setMaxWidth(260);
            try { courseSelector.getItems().setAll(courseRepository.courses()); } catch (SQLException e) { status.setText("Could not load courses."); }
            Button create = new Button("Create class"); create.setOnAction(event -> createClass());
            Button copyCode = new Button("Copy join code");
            copyCode.setDisable(true);
            copyCode.setOnAction(event -> copySelectedJoinCode());
            Button assign = new Button("Assign course"); assign.setOnAction(event -> createAssignment());
            Button announce = new Button("Post announcement"); announce.setOnAction(event -> createAnnouncement());
            Button addTeam = new Button("Add team member"); addTeam.setOnAction(event -> addTeamMember());
            Button removeTeam = new Button("Remove selected member"); removeTeam.setOnAction(event -> removeTeamMember());
            classrooms.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> copyCode.setDisable(selected == null));
            actions.getChildren().addAll(courseSelector, create, copyCode, assign, announce, addTeam, removeTeam);
        } else {
            Button join = new Button("Join with code"); join.setOnAction(event -> joinClass());
            actions.getChildren().add(join);
        }
        classrooms.setPlaceholder(new Label(authorization.allowed(Permission.AUTHOR_COURSES)
                ? "No classrooms yet. Create a class to get a join code."
                : "No classrooms yet. Join a class with your teacher's code."));
        classrooms.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(Classroom item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.name() + "  ·  " + item.courseTitle()
                        + (authorization.allowed(Permission.AUTHOR_COURSES) ? "  ·  code " + item.joinCode() : ""));
            }
        });
        classrooms.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> loadAssignments(selected));
        assignments.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> loadFeedback(selected));
        assignments.setPlaceholder(new Label("Select a classroom to see assignments and due dates."));
        assignments.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(ClassroomAssignment item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); return; }
                String completion = completedAssignmentIds.contains(item.id()) ? "✓ Completed  " : "Not completed  ";
                String due = item.dueAt() == null ? "" : "  · due " + formatDate(item.dueAt())
                        + (isOverdue(item) ? " (overdue)" : "");
                setText(completion + item + due);
            }
        });
        announcements.setPlaceholder(new Label("No announcements yet."));
        announcements.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(ClassroomAnnouncement item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.title() + "  ·  " + formatDate(item.createdAt()) + "\n" + item.body());
            }
        });
        teamMembers.setPlaceholder(new Label("No teaching team yet."));
        teamMembers.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(ClassroomMember item, boolean empty) {
                super.updateItem(item, empty); setText(empty || item == null ? null : item.toString());
            }
        });
        Button complete = new Button("Mark selected complete");
        complete.setOnAction(event -> completeSelectedAssignment());
        if (authorization.allowed(Permission.AUTHOR_COURSES)) complete.setVisible(false);
        Button openAssignment = new Button("Open assigned course");
        openAssignment.setDisable(true);
        openAssignment.setOnAction(event -> {
            ClassroomAssignment selected = assignments.getSelectionModel().getSelectedItem();
            if (selected != null && openCourse != null) openCourse.accept(selected.courseId());
        });
        assignments.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) ->
                openAssignment.setDisable(selected == null || openCourse == null));
        VBox review = new VBox(6);
        if (authorization.allowed(Permission.GRADE_ASSIGNMENTS)) {
            studentSelector.setPromptText("Student");
            scoreField.setPromptText("Score (0-100, optional)");
            feedbackField.setPromptText("Written feedback");
            feedbackField.setPrefRowCount(3);
            Button saveFeedback = new Button("Save feedback"); saveFeedback.setOnAction(event -> saveFeedback());
            Button history = new Button("View feedback history"); history.setOnAction(event -> viewFeedbackHistory());
            Button bulkFeedback = new Button("Apply to all students"); bulkFeedback.setOnAction(event -> saveBulkFeedback());
            review.getChildren().addAll(new Label("Review selected assignment"), studentSelector, scoreField, feedbackField, saveFeedback, history, bulkFeedback);
        } else review.getChildren().add(feedbackSummary);
        VBox left = new VBox(8, new Label("My classrooms"), classrooms, classroomSummary,
                new Label("Teaching team"), teamMembers, new Label("Announcements"), announcements); left.setPrefWidth(520);
        VBox right = new VBox(8, new Label("Assignments"), assignments, openAssignment, complete, review); right.setPrefWidth(520);
        FlowPane body = new FlowPane(18, 18, left, right);
        body.setPrefWrapLength(1080);
        body.setMaxWidth(Double.MAX_VALUE);
        VBox root = new VBox(14, heading, explanation, actions, body, status);
        VBox.setVgrow(body, javafx.scene.layout.Priority.ALWAYS);
        setCenter(root);
    }

    private void createClass() {
        Course course = courseSelector.getValue();
        if (course == null) { status.setText("Choose a course first."); return; }
        TextInputDialog dialog = new TextInputDialog(); dialog.setTitle("Create classroom"); dialog.setHeaderText("Name the class"); dialog.setContentText("Class name:");
        dialog.showAndWait().ifPresent(name -> {
            try { classroomService.create(name, course.id()); status.setText("Class created. Share its six-character join code with students."); refresh(); }
            catch (Exception e) { status.setText("Could not create classroom: " + e.getMessage()); }
        });
    }

    private void joinClass() {
        TextInputDialog dialog = new TextInputDialog(); dialog.setTitle("Join classroom"); dialog.setHeaderText("Enter your teacher's join code"); dialog.setContentText("Join code:");
        dialog.showAndWait().ifPresent(code -> {
            try { Classroom joined = classroomService.join(code); status.setText("Joined " + joined.name() + "."); refresh(); }
            catch (Exception e) { status.setText(e.getMessage()); }
        });
    }

    private void copySelectedJoinCode() {
        Classroom classroom = classrooms.getSelectionModel().getSelectedItem();
        if (classroom == null) { status.setText("Select a classroom first."); return; }
        ClipboardContent content = new ClipboardContent();
        content.putString(classroom.joinCode());
        Clipboard.getSystemClipboard().setContent(content);
        status.setText("Join code copied: " + classroom.joinCode());
    }

    private void createAssignment() {
        Classroom classroom = classrooms.getSelectionModel().getSelectedItem();
        if (classroom == null) { status.setText("Select a classroom first."); return; }
        TextInputDialog dialog = new TextInputDialog(); dialog.setTitle("Assign course"); dialog.setHeaderText("Create an assignment for " + classroom.name()); dialog.setContentText("Assignment title:");
        dialog.showAndWait().ifPresent(title -> {
            TextInputDialog dueDialog = new TextInputDialog();
            dueDialog.setTitle("Assign course"); dueDialog.setHeaderText("Optional due date (YYYY-MM-DD)"); dueDialog.setContentText("Due date:");
            dueDialog.showAndWait().ifPresent(dueText -> {
                try {
                    Instant dueAt = dueText.isBlank() ? null : LocalDate.parse(dueText.trim()).atStartOfDay().toInstant(ZoneOffset.UTC);
                    classroomService.assign(classroom.id(), title, classroom.courseId(), dueAt, true);
                    status.setText("Assignment created."); loadAssignments(classroom);
                } catch (DateTimeParseException e) { status.setText("Due date must use YYYY-MM-DD, for example 2026-09-01."); }
                catch (Exception e) { status.setText("Could not create assignment: " + e.getMessage()); }
            });
        });
    }

    private void createAnnouncement() {
        Classroom classroom = classrooms.getSelectionModel().getSelectedItem();
        if (classroom == null) { status.setText("Select a classroom first."); return; }
        TextInputDialog titleDialog = new TextInputDialog();
        titleDialog.setTitle("Post announcement"); titleDialog.setHeaderText("Announcement title"); titleDialog.setContentText("Title:");
        titleDialog.showAndWait().ifPresent(title -> {
            TextInputDialog bodyDialog = new TextInputDialog();
            bodyDialog.setTitle("Post announcement"); bodyDialog.setHeaderText("Announcement message"); bodyDialog.setContentText("Message:");
            bodyDialog.showAndWait().ifPresent(body -> {
                try { classroomService.announce(classroom.id(), title, body); status.setText("Announcement posted."); loadAnnouncements(classroom); }
                catch (Exception e) { status.setText("Could not post announcement: " + e.getMessage()); }
            });
        });
    }

    private void addTeamMember() {
        Classroom classroom = classrooms.getSelectionModel().getSelectedItem();
        if (classroom == null) { status.setText("Select a classroom first."); return; }
        if (!classroom.ownerUserId().equals(session.userId())) { status.setText("Only the classroom owner can manage the teaching team."); return; }
        TextInputDialog usernameDialog = new TextInputDialog();
        usernameDialog.setTitle("Add teaching team member"); usernameDialog.setHeaderText("Enter the existing user's username"); usernameDialog.setContentText("Username:");
        usernameDialog.showAndWait().ifPresent(username -> {
            ChoiceDialog<ClassroomRole> roleDialog = new ChoiceDialog<>(ClassroomRole.TEACHER,
                    ClassroomRole.TEACHER, ClassroomRole.ASSISTANT, ClassroomRole.OBSERVER);
            roleDialog.setTitle("Choose team role"); roleDialog.setHeaderText("Choose permissions for " + username); roleDialog.setContentText("Role:");
            roleDialog.showAndWait().ifPresent(role -> {
                try { classroomService.addTeamMember(classroom.id(), username, role); status.setText("Team member added."); loadTeamMembers(classroom); }
                catch (Exception e) { status.setText("Could not add team member: " + e.getMessage()); }
            });
        });
    }

    private void removeTeamMember() {
        Classroom classroom = classrooms.getSelectionModel().getSelectedItem();
        ClassroomMember member = teamMembers.getSelectionModel().getSelectedItem();
        if (classroom == null || member == null) { status.setText("Select a classroom and team member first."); return; }
        if (!classroom.ownerUserId().equals(session.userId())) { status.setText("Only the classroom owner can manage the teaching team."); return; }
        try { classroomService.removeTeamMember(classroom.id(), member.userId()); status.setText("Team member removed."); loadTeamMembers(classroom); }
        catch (Exception e) { status.setText("Could not remove team member: " + e.getMessage()); }
    }

    private void refresh() {
        try {
            classrooms.getItems().setAll(classroomService.classrooms());
            if (!classrooms.getItems().isEmpty()) classrooms.getSelectionModel().selectFirst();
            else {
                assignments.getItems().clear();
                announcements.getItems().clear();
                teamMembers.getItems().clear();
                classroomSummary.setText("");
            }
        }
        catch (SQLException e) { status.setText("Could not load classrooms: " + e.getMessage()); }
    }

    private void loadAssignments(Classroom classroom) {
        if (classroom == null) { assignments.getItems().clear(); return; }
        try {
            assignments.getItems().setAll(classroomService.assignments(classroom.id()));
            completedAssignmentIds.clear();
            completedAssignmentIds.addAll(classroomService.completed(classroom.id()));
            if (authorization.allowed(Permission.VIEW_ANALYTICS)) classroomSummary.setText(classroomService.teacherSummary(classroom.id()));
            else classroomSummary.setText("");
            if (authorization.allowed(Permission.GRADE_ASSIGNMENTS)) studentSelector.getItems().setAll(classroomService.students(classroom.id()));
            loadAnnouncements(classroom);
            loadTeamMembers(classroom);
            assignments.refresh();
        }
        catch (SQLException e) { status.setText("Could not load assignments: " + e.getMessage()); }
    }

    private void loadAnnouncements(Classroom classroom) {
        try { announcements.getItems().setAll(classroomService.announcements(classroom.id())); }
        catch (SQLException e) { status.setText("Could not load announcements: " + e.getMessage()); }
    }

    private void loadTeamMembers(Classroom classroom) {
        if (!authorization.allowed(Permission.AUTHOR_COURSES)) return;
        try { teamMembers.getItems().setAll(classroomService.teamMembers(classroom.id())); }
        catch (SQLException e) { status.setText("Could not load teaching team: " + e.getMessage()); }
    }

    private void completeSelectedAssignment() {
        ClassroomAssignment selected = assignments.getSelectionModel().getSelectedItem();
        if (selected == null) { status.setText("Select an assignment first."); return; }
        try {
            classroomService.complete(selected.id());
            completedAssignmentIds.add(selected.id());
            assignments.refresh();
            status.setText("Assignment marked complete.");
        } catch (SQLException e) { status.setText("Could not save assignment completion: " + e.getMessage()); }
    }

    private void loadFeedback(ClassroomAssignment assignment) {
        if (assignment == null || authorization.allowed(Permission.GRADE_ASSIGNMENTS)) return;
        try {
            feedbackSummary.setText(classroomService.feedback(assignment.id())
                    .map(item -> "Teacher feedback" + (item.score() == null ? "" : " · score " + item.score() + "/100") + ": " + item.feedback())
                    .orElse("No teacher feedback yet."));
        } catch (SQLException e) { feedbackSummary.setText("Could not load feedback."); }
    }

    private static String formatDate(Instant instant) {
        return instant == null ? "" : CLASSROOM_DATE.format(instant);
    }

    private static boolean isOverdue(ClassroomAssignment assignment) {
        return assignment.dueAt() != null && assignment.dueAt().isBefore(Instant.now());
    }

    private void saveFeedback() {
        ClassroomAssignment assignment = assignments.getSelectionModel().getSelectedItem();
        ClassroomStudent student = studentSelector.getValue();
        if (assignment == null || student == null) { status.setText("Select an assignment and student first."); return; }
        Integer score = null;
        try {
            if (!scoreField.getText().isBlank()) score = Integer.valueOf(scoreField.getText().trim());
            classroomService.grade(assignment.id(), student.userId(), score, feedbackField.getText());
            status.setText("Feedback saved for " + student.username() + ".");
            scoreField.clear(); feedbackField.clear();
        } catch (NumberFormatException e) { status.setText("Score must be a whole number from 0 to 100."); }
        catch (Exception e) { status.setText("Could not save feedback: " + e.getMessage()); }
    }

    private void saveBulkFeedback() {
        ClassroomAssignment assignment = assignments.getSelectionModel().getSelectedItem();
        if (assignment == null) { status.setText("Select an assignment first."); return; }
        if (studentSelector.getItems().isEmpty()) { status.setText("This classroom has no students yet."); return; }
        Integer score = null;
        try {
            if (!scoreField.getText().isBlank()) score = Integer.valueOf(scoreField.getText().trim());
            Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                    "Apply this score and feedback to " + studentSelector.getItems().size() + " students?",
                    ButtonType.CANCEL, ButtonType.OK);
            confirmation.setTitle("Confirm bulk grading");
            confirmation.setHeaderText("Apply feedback to the whole class");
            if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
            classroomService.gradeBulk(assignment.id(), studentSelector.getItems().stream().map(ClassroomStudent::userId).toList(),
                    score, feedbackField.getText());
            status.setText("Feedback applied to " + studentSelector.getItems().size() + " students.");
            scoreField.clear(); feedbackField.clear();
        } catch (NumberFormatException e) { status.setText("Score must be a whole number from 0 to 100."); }
        catch (Exception e) { status.setText("Could not apply bulk feedback: " + e.getMessage()); }
    }

    private void viewFeedbackHistory() {
        ClassroomAssignment assignment = assignments.getSelectionModel().getSelectedItem();
        ClassroomStudent student = studentSelector.getValue();
        if (assignment == null || student == null) { status.setText("Select an assignment and student first."); return; }
        try {
            var history = classroomService.feedbackHistory(assignment.id(), student.userId());
            Alert dialog = new Alert(Alert.AlertType.INFORMATION);
            dialog.setTitle("Feedback history");
            dialog.setHeaderText(student.username() + " · " + assignment.title());
            dialog.setContentText(history.isEmpty() ? "No feedback changes have been recorded." : String.join("\n", history.stream().map(Object::toString).toList()));
            dialog.showAndWait();
        } catch (Exception e) { status.setText("Could not load feedback history: " + e.getMessage()); }
    }
}
