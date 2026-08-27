package com.learnvlc;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.util.Duration;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.Slider;
import javafx.scene.control.ComboBox;
import javafx.scene.control.ListCell;
import javafx.scene.control.ToolBar;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ListView;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.TextField;
import javafx.scene.control.TextArea;
import javafx.scene.control.Tooltip;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.DirectoryChooser;
import javafx.stage.Stage;
import javafx.embed.swing.SwingNode;

import uk.co.caprica.vlcj.factory.discovery.NativeDiscovery;
import com.learnvlc.data.Database;
import com.learnvlc.data.ProgressRepository;
import com.learnvlc.data.CourseLibraryRepository;
import com.learnvlc.data.LessonAnnotationRepository;
import com.learnvlc.data.TranscriptRepository;
import com.learnvlc.data.WebVttParser;
import com.learnvlc.data.SubRipParser;
import com.learnvlc.data.QuizRepository;
import com.learnvlc.data.PracticeRepository;
import com.learnvlc.data.CompletionRepository;
import com.learnvlc.data.CourseManifestImporter;
import com.learnvlc.data.AnalyticsRepository;
import com.learnvlc.data.PrivacyRepository;
import com.learnvlc.data.EnvironmentDiagnostics;
import com.learnvlc.data.DatabaseBackupService;
import com.learnvlc.data.LibraryArchiveService;
import com.learnvlc.model.Bookmark;
import com.learnvlc.model.LessonNote;
import com.learnvlc.model.Lesson;
import com.learnvlc.model.LessonProgress;
import com.learnvlc.model.Course;
import com.learnvlc.model.CourseImportPreview;
import com.learnvlc.model.Module;
import com.learnvlc.model.QuizQuestion;
import com.learnvlc.model.TranscriptCue;
import com.learnvlc.model.StudyEvent;
import com.learnvlc.player.PlaybackService;
import com.learnvlc.auth.AuthService;
import com.learnvlc.auth.AuthSession;
import com.learnvlc.auth.HttpSyncClient;
import com.learnvlc.auth.AuthorizationService;
import com.learnvlc.auth.ClassroomService;
import com.learnvlc.auth.CourseWorkspaceService;
import com.learnvlc.auth.Permission;
import com.learnvlc.auth.SyncConfiguration;
import com.learnvlc.auth.SyncCoordinator;
import com.learnvlc.data.AuthRepository;
import com.learnvlc.data.ClassroomRepository;
import com.learnvlc.data.CourseWorkspaceRepository;
import com.learnvlc.data.ActivityRepository;
import com.learnvlc.ui.AuthDialog;
import com.learnvlc.ui.ClassroomScreen;
import com.learnvlc.ui.GradebookScreen;
import com.learnvlc.ui.CourseWorkspaceScreen;
import com.learnvlc.ui.ActivityFeedScreen;
import com.learnvlc.ui.AppScreen;
import com.learnvlc.ui.AppState;
import com.learnvlc.ui.FirstRunOnboarding;
import com.learnvlc.ui.ScreenNavigator;
import com.learnvlc.ui.UiFeedback;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;

/** Entry point for the Learn VLC desktop application. */
public final class LearnVlcApp extends Application {
    private PlaybackService playback;
    private Database database;
    private ProgressRepository progressRepository;
    private Timeline progressTimer;
    private Timeline syncTimer;
    private SyncCoordinator syncCoordinator;
    private boolean syncInFlight;
    private Slider timeline;
    private Label timeLabel;
    private Label status;
    private CourseLibraryRepository libraryRepository;
    private LessonAnnotationRepository annotationRepository;
    private TranscriptRepository transcriptRepository;
    private QuizRepository quizRepository;
    private PracticeRepository practiceRepository;
    private CompletionRepository completionRepository;
    private AnalyticsRepository analyticsRepository;
    private PrivacyRepository privacyRepository;
    private ListView<Lesson> lessonList;
    private ListView<Bookmark> bookmarkList;
    private ListView<LessonNote> noteList;
    private ListView<StudyEvent> timelineList;
    private ListView<TranscriptCue> transcriptList;
    private TextField transcriptSearch;
    private List<TranscriptCue> transcriptCues = new ArrayList<>();
    private String selectedCourseId;
    private Label courseTitle;
    private Label courseProgress;
    private ComboBox<Course> courseSelector;
    private ComboBox<Module> moduleSelector;
    private ComboBox<Double> speedSelector;
    private final Preferences playbackPreferences = Preferences.userNodeForPackage(LearnVlcApp.class);
    private BorderPane mainRoot;
    private VBox learningSidebar;
    private VBox annotationPane;
    private boolean focusMode;
    private final Map<String, Integer> lessonProgressPercent = new HashMap<>();
    private final Set<String> completedQuizLessons = new HashSet<>();
    private final Set<String> lessonsWithQuiz = new HashSet<>();
    private final Set<String> completedLessons = new HashSet<>();
    private final Set<String> practiceSubmittedLessons = new HashSet<>();
    private List<Lesson> moduleLessons = new ArrayList<>();
    private ComboBox<String> lessonFilter;
    private Lesson currentLesson;
    private String currentVideoPath;
    private long lastAnalyticsTimeMs = -1;
    private List<QuizQuestion> currentQuizQuestions = new ArrayList<>();
    private final Set<Long> promptedRecallQuestions = new HashSet<>();
    private final AppState appState = new AppState();
    private UiFeedback feedback;
    private ScreenNavigator navigator;
    private AuthRepository authRepository;
    private AuthService authService;
    private final AuthorizationService authorization = new AuthorizationService();
    private AuthSession authSession;
    private ClassroomRepository classroomRepository;
    private CourseWorkspaceRepository courseWorkspaceRepository;
    private ActivityRepository activityRepository;
    private Exception databaseStartupFailure;
    private FlowPane libraryCourseCards;
    private Label libraryWelcome;
    private Label librarySummary;
    private TextField librarySearch;
    private ComboBox<String> libraryProgressFilter;
    private List<Course> libraryCourses = new ArrayList<>();
    private Label playerLessonTitle;
    private Label playerLessonMeta;
    private Button previousLessonButton;
    private Button nextLessonButton;
    private Button continueLearningButton;
    private Stage primaryStage;
    private Label analyticsWatched;
    private Label analyticsCompleted;
    private Label analyticsQuiz;
    private ListView<String> analyticsReviewList;

    @Override
    public void start(Stage stage) {
        primaryStage = stage;
        stage.setTitle("Learn VLC");
        stage.setMinWidth(760);
        stage.setMinHeight(600);

        status = new Label("Ready. Choose a course video to begin.");
        status.getStyleClass().add("status");
        feedback = new UiFeedback(status);

        Button openButton = new Button("Open course video");
        openButton.setOnAction(event -> chooseVideo(stage));
        Button transcriptButton = new Button("Import transcript");
        transcriptButton.setOnAction(event -> importTranscript(stage));
        Button courseButton = new Button("Import course folder");
        courseButton.setOnAction(event -> importCourseFolder(stage));
        Button quizButton = new Button("Quiz");
        quizButton.setOnAction(event -> showQuiz());
        Button practiceButton = new Button("Practice");
        practiceButton.setOnAction(event -> showPractice());
        Button setupButton = new Button("Setup check");
        setupButton.setOnAction(event -> showEnvironmentCheck());
        Button restoreButton = new Button("Restore backup");
        restoreButton.setOnAction(event -> restoreBackup(stage));
        Button analyticsButton = new Button("Analytics");
        analyticsButton.setOnAction(event -> showAnalytics());
        Button exportButton = new Button("Export library");
        exportButton.setOnAction(event -> exportLibrary(stage));
        Button signOutButton = new Button("Sign out");
        signOutButton.setOnAction(event -> signOut(stage));

        Button playButton = new Button("Play");
        playButton.setTooltip(new Tooltip("Play the selected lesson"));
        playButton.setOnAction(event -> { if (playback != null) playback.play(); });
        Button pauseButton = new Button("Pause");
        pauseButton.setTooltip(new Tooltip("Pause playback"));
        pauseButton.setOnAction(event -> { if (playback != null) playback.pause(); });
        Button stopButton = new Button("Stop");
        stopButton.setTooltip(new Tooltip("Stop playback and return to the beginning"));
        stopButton.setOnAction(event -> { if (playback != null) playback.stop(); });
        Button replayButton = new Button("−10s");
        replayButton.setTooltip(new Tooltip("Rewind 10 seconds"));
        replayButton.setOnAction(event -> seekRelative(-10_000));
        Button forwardButton = new Button("+10s");
        forwardButton.setTooltip(new Tooltip("Skip forward 10 seconds"));
        forwardButton.setOnAction(event -> seekRelative(10_000));
        Button frameBackButton = new Button("Frame −");
        frameBackButton.setOnAction(event -> seekRelative(-100));
        Button frameForwardButton = new Button("Frame +");
        frameForwardButton.setOnAction(event -> seekRelative(100));
        Button bookmarkButton = new Button("Bookmark");
        bookmarkButton.setTooltip(new Tooltip("Save this moment in the lesson"));
        bookmarkButton.setOnAction(event -> addBookmark());
        Button noteButton = new Button("Note");
        noteButton.setTooltip(new Tooltip("Add a note at the current time"));
        noteButton.setOnAction(event -> addNote());
        speedSelector = new ComboBox<>();
        speedSelector.getItems().addAll(0.75, 1.0, 1.25, 1.5, 2.0);
        speedSelector.setValue(1.0);
        speedSelector.setOnAction(event -> {
            if (playback != null) playback.setRate(speedSelector.getValue());
            if (currentLesson != null) playbackPreferences.putDouble("speed." + currentLesson.id(), speedSelector.getValue());
        });
        timeline = new Slider(0, 1, 0);
        timeline.setPrefWidth(420);
        timeline.setDisable(true);
        timeline.setOnMouseReleased(event -> { if (playback != null) playback.seekTo((long) timeline.getValue()); });
        timeLabel = new Label("00:00 / 00:00");
        ToolBar controls = new ToolBar(playButton, pauseButton, stopButton, replayButton, forwardButton,
                frameBackButton, frameForwardButton, bookmarkButton, noteButton,
                timeline, timeLabel, new Label("Speed"), speedSelector);

        lessonList = new ListView<>();
        lessonList.setPlaceholder(new Label("No lessons yet"));
        lessonList.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(Lesson item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) { setText(null); return; }
                int progress = lessonProgressPercent.getOrDefault(item.id(), 0);
                String quiz = completedQuizLessons.contains(item.id()) ? "  ✓ quiz" : "";
                boolean complete = completedLessons.contains(item.id());
                String progressLabel = masteryLabel(item);
                setText(item.title() + "  ·  " + progressLabel + quiz);
            }
        });
        lessonList.setOnMouseClicked(event -> openSelectedLesson(stage));
        lessonFilter = new ComboBox<>();
        lessonFilter.getItems().addAll("All lessons", "In progress", "Completed");
        lessonFilter.getSelectionModel().selectFirst();
        lessonFilter.setMaxWidth(Double.MAX_VALUE);
        lessonFilter.setOnAction(event -> applyLessonFilter());
        courseTitle = new Label("Introduction to Focus");
        courseProgress = new Label("0% complete");
        courseSelector = new ComboBox<>();
        courseSelector.setPromptText("Course");
        courseSelector.setMaxWidth(Double.MAX_VALUE);
        courseSelector.setOnAction(event -> loadSelectedCourse());
        moduleSelector = new ComboBox<>();
        moduleSelector.setPromptText("Module");
        moduleSelector.setMaxWidth(Double.MAX_VALUE);
        moduleSelector.setOnAction(event -> loadSelectedModule());
        learningSidebar = new VBox(12, new Label("MY LEARNING"), courseTitle, courseProgress,
                courseSelector, moduleSelector, lessonFilter, lessonList);
        learningSidebar.setPadding(new Insets(22));
        learningSidebar.setPrefWidth(190);
        learningSidebar.getStyleClass().add("sidebar");

        bookmarkList = new ListView<>();
        bookmarkList.setPlaceholder(new Label("No bookmarks yet"));
        bookmarkList.setCellFactory(list -> new ListCell<>() {
            private final MenuItem delete = new MenuItem("Delete bookmark");
            private final ContextMenu menu = new ContextMenu(delete);

            {
                delete.setOnAction(event -> {
                    Bookmark item = getItem();
                    if (item != null) deleteBookmark(item);
                });
            }

            @Override protected void updateItem(Bookmark item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatTime(item.timeMs()) + "  " + item.label());
                setContextMenu(empty || item == null ? null : menu);
            }
        });
        bookmarkList.setOnMouseClicked(event -> seekToSelectedBookmark());
        bookmarkList.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.DELETE) {
                Bookmark item = bookmarkList.getSelectionModel().getSelectedItem();
                if (item != null) deleteBookmark(item);
            }
        });

        noteList = new ListView<>();
        noteList.setPlaceholder(new Label("No notes yet"));
        noteList.setCellFactory(list -> new ListCell<>() {
            private final MenuItem delete = new MenuItem("Delete note");
            private final ContextMenu menu = new ContextMenu(delete);

            {
                delete.setOnAction(event -> {
                    LessonNote item = getItem();
                    if (item != null) deleteNote(item);
                });
            }

            @Override protected void updateItem(LessonNote item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatTime(item.timeMs()) + "  " + item.text());
                setContextMenu(empty || item == null ? null : menu);
            }
        });
        noteList.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2) editSelectedNote();
            else seekToSelectedNote();
        });
        noteList.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.DELETE) {
                LessonNote item = noteList.getSelectionModel().getSelectedItem();
                if (item != null) deleteNote(item);
            }
        });
        timelineList = new ListView<>();
        timelineList.setPlaceholder(new Label("Your bookmarks and notes will appear here."));
        timelineList.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(StudyEvent item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatTime(item.timeMs()) + "  [" + item.type() + "]  " + item.text());
            }
        });
        timelineList.setOnMouseClicked(event -> seekToSelectedTimelineEvent());
        annotationPane = new VBox(8, new Label("STUDY TIMELINE"), timelineList,
                new Label("BOOKMARKS"), bookmarkList, new Label("NOTES"), noteList);
        annotationPane.setPadding(new Insets(16));
        annotationPane.setPrefWidth(280);
        annotationPane.getStyleClass().add("sidebar");

        StackPane videoArea = createVideoArea();
        playerLessonTitle = new Label("Choose a lesson to begin");
        playerLessonTitle.getStyleClass().add("player-lesson-title");
        playerLessonMeta = new Label("Select a lesson from the course outline.");
        playerLessonMeta.getStyleClass().add("player-lesson-meta");
        previousLessonButton = new Button("‹ Previous");
        previousLessonButton.getStyleClass().add("player-navigation-button");
        previousLessonButton.setOnAction(event -> navigateLesson(stage, -1));
        nextLessonButton = new Button("Next ›");
        nextLessonButton.getStyleClass().add("player-navigation-button");
        nextLessonButton.setOnAction(event -> navigateLesson(stage, 1));
        HBox lessonNavigation = new HBox(8, previousLessonButton, nextLessonButton);
        lessonNavigation.setAlignment(Pos.CENTER_RIGHT);
        VBox lessonHeading = new VBox(3, playerLessonTitle, playerLessonMeta);
        HBox playerHeader = new HBox(lessonHeading, lessonNavigation);
        playerHeader.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(lessonHeading, javafx.scene.layout.Priority.ALWAYS);
        playerHeader.getStyleClass().add("player-header");
        transcriptSearch = new TextField();
        transcriptSearch.setPromptText("Search transcript");
        transcriptSearch.textProperty().addListener((observable, oldValue, newValue) -> renderTranscript(newValue));
        transcriptList = new ListView<>();
        transcriptList.setPlaceholder(new Label("Import a WebVTT transcript to search and jump through this lesson."));
        transcriptList.setCellFactory(list -> new ListCell<>() {
            @Override protected void updateItem(TranscriptCue item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : formatTime(item.startMs()) + "  " + item.text());
            }
        });
        transcriptList.setOnMouseClicked(event -> seekToSelectedCue());
        Button copyCueButton = new Button("Copy cue");
        copyCueButton.setOnAction(event -> copySelectedCue());
        Button noteCueButton = new Button("Note from cue");
        noteCueButton.setOnAction(event -> noteFromSelectedCue());
        transcriptList.setOnKeyPressed(event -> {
            if (event.getCode() == javafx.scene.input.KeyCode.ENTER) seekToSelectedCue();
            if (event.isShortcutDown() && event.getCode() == javafx.scene.input.KeyCode.C) copySelectedCue();
        });
        ToolBar transcriptTools = new ToolBar(transcriptSearch, copyCueButton, noteCueButton);
        VBox transcriptPanel = new VBox(8, new Label("TRANSCRIPT"), transcriptTools, transcriptList);
        transcriptPanel.setPadding(new Insets(12, 0, 0, 0));
        VBox center = new VBox(playerHeader, videoArea, transcriptPanel);
        VBox.setVgrow(videoArea, javafx.scene.layout.Priority.ALWAYS);
        mainRoot = new BorderPane();
        mainRoot.setLeft(learningSidebar);
        mainRoot.setRight(annotationPane);
        mainRoot.setCenter(center);
        Button focusButton = new Button("Focus mode");
        focusButton.setOnAction(event -> toggleFocusMode());
        Button shortcutsButton = new Button("Keyboard shortcuts");
        shortcutsButton.setOnAction(event -> showShortcuts());
        mainRoot.setTop(new VBox(new ToolBar(openButton, transcriptButton, courseButton, quizButton, practiceButton, setupButton,
                restoreButton, analyticsButton, exportButton, focusButton, shortcutsButton, signOutButton), controls));
        mainRoot.setBottom(status);
        BorderPane.setMargin(status, new Insets(8, 12, 8, 12));

        navigator = new ScreenNavigator(appState, screen -> {
            if (!screenAllowed(screen)) {
                feedback.info("Your role does not have access to the " + screen.label() + " area.");
                return;
            }
            appState.screenProperty().set(screen);
            navigator.show(screen);
        }, () -> signOut(stage));
        navigator.register(AppScreen.LIBRARY, createLibraryScreen(stage));
        navigator.register(AppScreen.PLAYER, mainRoot);
        navigator.register(AppScreen.AUTHORING, createAuthoringScreen(stage));
        navigator.register(AppScreen.ANALYTICS, createAnalyticsScreen());
        navigator.register(AppScreen.SETTINGS, createSettingsScreen(stage));
        navigator.setAvailableScreens(EnumSet.of(AppScreen.LIBRARY, AppScreen.PLAYER));
        appState.screenProperty().set(AppScreen.LIBRARY);
        navigator.show(AppScreen.LIBRARY);

        Scene scene = new Scene(navigator, 1100, 700);
        scene.getStylesheets().add(getClass().getResource("/app.css").toExternalForm());
        stage.setScene(scene);
        stage.widthProperty().addListener((obs, oldWidth, newWidth) -> updatePlayerLayout(newWidth.doubleValue()));
        stage.show();
        updatePlayerLayout(stage.getWidth());

        initialiseDatabase();
        if (!authenticate(stage)) {
            stage.close();
            Platform.exit();
            return;
        }
        // Rebuild the dashboard after authentication so quick actions match the user's role.
        rebindUserRepositories();
        navigator.register(AppScreen.LIBRARY, createLibraryScreen(stage));
        navigator.register(AppScreen.CLASSROOM, new ClassroomScreen(classroomRepository, libraryRepository,
                authSession, authorization, this::openAssignedCourse));
        navigator.register(AppScreen.GRADEBOOK, new GradebookScreen(classroomRepository,
                new ClassroomService(classroomRepository, authorization, authSession)));
        navigator.register(AppScreen.WORKSPACE, new CourseWorkspaceScreen(new CourseWorkspaceService(
                courseWorkspaceRepository, libraryRepository, quizRepository, practiceRepository, authorization, authSession)));
        navigator.register(AppScreen.ACTIVITY, new ActivityFeedScreen(new ActivityRepository(database),
                new ClassroomService(classroomRepository, authorization, authSession), authSession));
        navigator.setUser(authSession.username(), authSession.roles().stream().map(Enum::name).sorted()
                .reduce((left, right) -> left + " · " + right).orElse(""));
        refreshAnalyticsDashboard();
        EnumSet<AppScreen> availableScreens = EnumSet.noneOf(AppScreen.class);
        for (AppScreen screen : AppScreen.values()) if (screenAllowed(screen)) availableScreens.add(screen);
        navigator.setAvailableScreens(availableScreens);
        loadLibrary();
        initialiseVlc(videoArea);
        progressTimer = new Timeline(new KeyFrame(Duration.seconds(1), event -> updateProgress()));
        progressTimer.setCycleCount(Timeline.INDEFINITE);
        progressTimer.play();
        configureSynchronization();
        new FirstRunOnboarding(LearnVlcApp.class).showIfNeeded();
    }

    private VBox createLibraryScreen(Stage stage) {
        libraryWelcome = new Label("Welcome to Learn VLC");
        libraryWelcome.getStyleClass().add("dashboard-welcome");
        librarySummary = new Label("Your offline learning space is ready.");
        librarySummary.getStyleClass().add("dashboard-summary");
        Button importButton = new Button("Import course folder");
        importButton.getStyleClass().add("primary-action");
        importButton.setOnAction(event -> importCourseFolder(stage));
        Button continueButton = new Button("Continue learning");
        continueButton.getStyleClass().add("secondary-action");
        continueLearningButton = continueButton;
        continueButton.setTooltip(new Tooltip("Open your most recently selected lesson"));
        continueButton.setOnAction(event -> {
            if (currentLesson == null && lessonList != null && !lessonList.getItems().isEmpty()) {
                lessonList.getSelectionModel().selectFirst();
                currentLesson = lessonList.getSelectionModel().getSelectedItem();
                appState.currentLessonProperty().set(currentLesson);
                updatePlayerHeader();
            }
            appState.screenProperty().set(AppScreen.PLAYER);
            navigator.show(AppScreen.PLAYER);
        });
        HBox heroActions = new HBox(10, importButton, continueButton);
        VBox hero = new VBox(7, libraryWelcome, librarySummary, heroActions);
        hero.getStyleClass().add("dashboard-hero");

        Label coursesHeading = new Label("Your courses");
        coursesHeading.getStyleClass().add("dashboard-section-title");
        librarySearch = new TextField();
        librarySearch.setPromptText("Search courses");
        librarySearch.setPrefWidth(240);
        librarySearch.textProperty().addListener((obs, old, value) -> renderLibraryCourses());
        libraryProgressFilter = new ComboBox<>();
        libraryProgressFilter.getItems().addAll("All courses", "Not started", "In progress", "Completed");
        libraryProgressFilter.getSelectionModel().selectFirst();
        libraryProgressFilter.setOnAction(event -> renderLibraryCourses());
        HBox coursesHeader = new HBox(12, coursesHeading, librarySearch, libraryProgressFilter);
        coursesHeader.setAlignment(Pos.CENTER_LEFT);
        libraryCourseCards = new FlowPane(16, 16);
        libraryCourseCards.setPrefWrapLength(780);
        libraryCourseCards.getStyleClass().add("course-card-grid");
        ScrollPane courseScroll = new ScrollPane(libraryCourseCards);
        courseScroll.setFitToWidth(true);
        courseScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        courseScroll.setPrefHeight(360);
        courseScroll.getStyleClass().add("dashboard-scroll");

        Label quickHeading = new Label("Quick actions");
        quickHeading.getStyleClass().add("dashboard-section-title");
        HBox quickActions = new HBox(10);
        quickActions.getStyleClass().add("quick-actions");
        quickActions.getChildren().addAll(new Label("Start with a course, then track progress from the Learn screen."));
        if (authorization.allowed(Permission.AUTHOR_COURSES)) {
            Button author = new Button("Open authoring");
            author.setOnAction(event -> showScreen(AppScreen.AUTHORING));
            quickActions.getChildren().add(author);
        }
        if (authorization.allowed(Permission.VIEW_ANALYTICS)) {
            Button analytics = new Button("View analytics");
            analytics.setOnAction(event -> showScreen(AppScreen.ANALYTICS));
            quickActions.getChildren().add(analytics);
        }
        VBox screen = new VBox(22, hero, coursesHeader, courseScroll, quickHeading, quickActions);
        screen.setPadding(new Insets(28));
        VBox.setVgrow(courseScroll, javafx.scene.layout.Priority.ALWAYS);
        screen.getStyleClass().add("screen");
        return screen;
    }

    private void showScreen(AppScreen screen) {
        appState.screenProperty().set(screen);
        if (navigator != null) navigator.show(screen);
    }

    private void refreshLibraryDashboard() {
        if (libraryCourseCards == null || libraryRepository == null) return;
        try {
            libraryCourses = libraryRepository.courses();
            librarySummary.setText(libraryCourses.size() + (libraryCourses.size() == 1 ? " course" : " courses")
                    + " available in your local library.");
            if (authSession != null) libraryWelcome.setText("Welcome back, " + authSession.username());
            if (continueLearningButton != null) continueLearningButton.setDisable(libraryCourses.isEmpty());
            renderLibraryCourses();
        } catch (Exception e) { status.setText("Could not load dashboard: " + e.getMessage()); }
    }

    private void renderLibraryCourses() {
        if (libraryCourseCards == null) return;
        libraryCourseCards.getChildren().clear();
        String query = librarySearch == null ? "" : librarySearch.getText().trim().toLowerCase();
        String progressFilter = libraryProgressFilter == null ? "All courses" : libraryProgressFilter.getValue();
        List<Course> visibleCourses = libraryCourses.stream()
                .filter(course -> query.isBlank()
                        || course.title().toLowerCase().contains(query)
                        || course.description().toLowerCase().contains(query))
                .filter(course -> matchesProgressFilter(course, progressFilter))
                .toList();
        if (libraryCourses.isEmpty()) {
                Button importEmpty = new Button("Import your first course");
                importEmpty.getStyleClass().add("primary-action");
                importEmpty.setOnAction(event -> importCourseFolder(primaryStage));
                VBox empty = new VBox(8,
                        new Label("Your library is empty"),
                        new Label("Import a course folder to begin learning offline."),
                        importEmpty);
                empty.getStyleClass().add("dashboard-empty");
                libraryCourseCards.getChildren().add(empty);
                return;
            }
        if (visibleCourses.isEmpty()) {
            Label empty = new Label("No courses match your search. Try a different title or description.");
            empty.getStyleClass().add("dashboard-empty");
            libraryCourseCards.getChildren().add(empty);
            return;
        }
        for (Course course : visibleCourses) {
            try { libraryCourseCards.getChildren().add(createCourseCard(course)); }
            catch (Exception e) { status.setText("Could not load course card: " + e.getMessage()); }
        }
    }

    private boolean matchesProgressFilter(Course course, String filter) {
        if (filter == null || filter.equals("All courses")) return true;
        try {
            int progress = libraryRepository.courseProgressPercent(course.id());
            return switch (filter) {
                case "Not started" -> progress == 0;
                case "In progress" -> progress > 0 && progress < 90;
                case "Completed" -> progress >= 90;
                default -> true;
            };
        } catch (Exception e) {
            status.setText("Could not load course progress: " + e.getMessage());
            return false;
        }
    }

    private VBox createCourseCard(Course course) throws Exception {
        Label title = new Label(course.title());
        title.getStyleClass().add("course-card-title");
        Label description = new Label(course.description().isBlank() ? "Local video course" : course.description());
        description.setWrapText(true);
        description.getStyleClass().add("course-card-description");
        int progress = libraryRepository.courseProgressPercent(course.id());
        Label progressLabel = new Label(progress == 0 ? "Not started" : progress + "% watched");
        progressLabel.getStyleClass().add("course-card-progress-label");
        ProgressBar progressBar = new ProgressBar(progress / 100.0);
        progressBar.setMaxWidth(Double.MAX_VALUE);
        Button open = new Button(progress == 0 ? "Start course" : "Continue course");
        open.getStyleClass().add("course-card-action");
        open.setMaxWidth(Double.MAX_VALUE);
        open.setOnAction(event -> {
            courseSelector.getSelectionModel().select(course);
            loadSelectedCourse();
            showScreen(AppScreen.PLAYER);
        });
        VBox card = new VBox(10, title, description, progressLabel, progressBar, open);
        card.setPrefWidth(245);
        card.setMinHeight(170);
        card.getStyleClass().add("course-card");
        return card;
    }

    private VBox createAuthoringScreen(Stage stage) {
        Label heading = new Label("Course authoring");
        heading.getStyleClass().add("screen-heading");
        Label description = new Label("Create a course by importing a folder containing videos or a validated course.json manifest.");
        Button importButton = new Button("Import course folder");
        importButton.setOnAction(event -> importCourseFolder(stage));
        Button openPlayer = new Button("Open learning player");
        openPlayer.setOnAction(event -> {
            appState.screenProperty().set(AppScreen.PLAYER);
            navigator.show(AppScreen.PLAYER);
        });
        VBox screen = new VBox(14, heading, description, importButton, openPlayer);
        screen.setPadding(new Insets(28));
        screen.getStyleClass().add("screen");
        return screen;
    }

    private VBox createAnalyticsScreen() {
        Label heading = new Label("Analytics");
        heading.getStyleClass().add("screen-heading");
        Label description = new Label("Review watched time, lesson completion, quiz accuracy, and recommended review.");
        analyticsWatched = new Label("—");
        analyticsCompleted = new Label("—");
        analyticsQuiz = new Label("—");
        for (Label value : List.of(analyticsWatched, analyticsCompleted, analyticsQuiz)) value.getStyleClass().add("analytics-value");
        VBox watched = analyticsCard("Watched time", analyticsWatched);
        VBox completed = analyticsCard("Completed lessons", analyticsCompleted);
        VBox quiz = analyticsCard("Quiz accuracy", analyticsQuiz);
        HBox metrics = new HBox(12, watched, completed, quiz);
        analyticsReviewList = new ListView<>();
        analyticsReviewList.setPlaceholder(new Label("No review recommendations yet."));
        analyticsReviewList.setPrefHeight(180);
        Button refresh = new Button("Refresh analytics");
        refresh.setOnAction(event -> refreshAnalyticsDashboard());
        VBox screen = new VBox(14, heading, description, metrics, new Label("Recommended review"), analyticsReviewList, refresh);
        screen.setPadding(new Insets(28));
        VBox.setVgrow(analyticsReviewList, javafx.scene.layout.Priority.ALWAYS);
        screen.getStyleClass().add("screen");
        return screen;
    }

    private VBox analyticsCard(String title, Label value) {
        Label heading = new Label(title);
        heading.getStyleClass().add("analytics-card-title");
        VBox card = new VBox(6, heading, value);
        card.setPrefWidth(180);
        card.getStyleClass().add("analytics-card");
        return card;
    }

    private void refreshAnalyticsDashboard() {
        if (analyticsWatched == null || analyticsRepository == null) return;
        try {
            analyticsWatched.setText(analyticsRepository.watchedMinutes() + " min");
            analyticsCompleted.setText(String.valueOf(analyticsRepository.completedLessons()));
            analyticsQuiz.setText(analyticsRepository.quizAccuracyPercent() + "%");
            analyticsReviewList.getItems().setAll(analyticsRepository.reviewRecommendations());
        } catch (Exception e) { status.setText("Could not load analytics: " + e.getMessage()); }
    }

    private VBox createSettingsScreen(Stage stage) {
        Label heading = new Label("Settings and maintenance");
        heading.getStyleClass().add("screen-heading");
        Button setup = new Button("Run setup check");
        setup.setOnAction(event -> showEnvironmentCheck());
        Button export = new Button("Export library backup");
        export.setOnAction(event -> exportLibrary(stage));
        Button restore = new Button("Restore library backup");
        restore.setOnAction(event -> restoreBackup(stage));
        Button createUser = new Button("Create user");
        createUser.setOnAction(event -> {
            if (require(Permission.MANAGE_USERS) && AuthDialog.createUser(stage, authService))
                feedback.info("User account created.");
        });
        Button deleteLearningData = new Button("Delete my learning data");
        deleteLearningData.setOnAction(event -> deleteOwnLearningData());
        Label privacy = new Label("Your learning data is stored locally in the Learn VLC data folder.");
        VBox screen = new VBox(14, heading, privacy, setup, export, restore, createUser, deleteLearningData);
        screen.setPadding(new Insets(28));
        screen.getStyleClass().add("screen");
        return screen;
    }

    private StackPane createVideoArea() {
        Label welcome = new Label("Learn VLC\n\nOpen a local course video to start learning offline.");
        welcome.setAlignment(Pos.CENTER);
        welcome.getStyleClass().add("welcome");
        return new StackPane(welcome);
    }

    private void initialiseVlc(StackPane videoArea) {
        configureBundledVlc();
        if (!new NativeDiscovery().discover()) {
            status.setText("VLC was not found. Install VLC, then restart Learn VLC.");
            return;
        }

        playback = new PlaybackService();
        videoArea.getChildren().setAll(playback.createVideoNode());
        status.setText("VLC connected. Choose a course video to begin.");
    }

    /** Allows an MSI built with -VlcHome to use its private runtime before system discovery. */
    private void configureBundledVlc() {
        try {
            Path location = Path.of(LearnVlcApp.class.getProtectionDomain().getCodeSource()
                    .getLocation().toURI()).getParent().resolve("vlc");
            Path libvlc = location.resolve("libvlc.dll");
            if (Files.isRegularFile(libvlc)) {
                System.setProperty("jna.library.path", location.toString());
                System.setProperty("VLC_PLUGIN_PATH", location.resolve("plugins").toString());
                status.setText("Bundled VLC runtime detected.");
            }
        } catch (Exception ignored) {
            // System VLC discovery remains available if the packaged layout is different.
        }
    }

    private void initialiseDatabase() {
        try {
            database = new Database();
            authRepository = new AuthRepository(database);
            authService = new AuthService(authRepository);
            classroomRepository = new ClassroomRepository(database);
            courseWorkspaceRepository = new CourseWorkspaceRepository(database);
            activityRepository = new ActivityRepository(database);
            progressRepository = new ProgressRepository(database);
            libraryRepository = new CourseLibraryRepository(database);
            annotationRepository = new LessonAnnotationRepository(database);
            transcriptRepository = new TranscriptRepository(database);
            quizRepository = new QuizRepository(database);
            practiceRepository = new PracticeRepository(database, "legacy-user");
            completionRepository = new CompletionRepository(database);
            analyticsRepository = new AnalyticsRepository(database);
            privacyRepository = new PrivacyRepository(database);
        } catch (Exception e) {
            databaseStartupFailure = e;
            status.setText("Database unavailable: " + e.getMessage());
        }
    }

    private void rebindUserRepositories() {
        if (database == null || authSession == null) return;
        String userId = authSession.userId();
        progressRepository = new ProgressRepository(database, userId);
        annotationRepository = new LessonAnnotationRepository(database, userId);
        quizRepository = new QuizRepository(database, userId);
        practiceRepository = new PracticeRepository(database, userId);
        completionRepository = new CompletionRepository(database, userId);
        analyticsRepository = new AnalyticsRepository(database, userId);
        libraryRepository = new CourseLibraryRepository(database, userId);
    }

    private void configureSynchronization() {
        String endpoint = System.getProperty("learnvlc.sync.endpoint", System.getenv("LEARN_VLC_SYNC_ENDPOINT"));
        String token = System.getProperty("learnvlc.sync.token", System.getenv("LEARN_VLC_SYNC_TOKEN"));
        if (token == null || token.isBlank()) token = authSession == null ? null : authSession.externalAccessToken();
        try {
            SyncConfiguration configuration = SyncConfiguration.fromRuntime(endpoint, token);
            if (configuration == null) return;
            syncCoordinator = new SyncCoordinator(new com.learnvlc.data.SyncOutboxRepository(database),
                    new HttpSyncClient(configuration.pushEndpoint(), configuration.pullEndpoint(), () -> configuration.accessToken()),
                    authSession.userId());
            syncTimer = new Timeline(new KeyFrame(Duration.seconds(30), event -> syncInBackground()));
            syncTimer.setCycleCount(Timeline.INDEFINITE);
            syncTimer.play();
            syncInBackground();
        } catch (Exception e) { status.setText("Sync configuration rejected: " + e.getMessage()); }
    }

    private void syncInBackground() {
        if (syncCoordinator == null || syncInFlight) return;
        syncInFlight = true;
        javafx.concurrent.Task<Void> task = new javafx.concurrent.Task<>() {
            @Override protected Void call() throws Exception {
                syncCoordinator.pushPending(100);
                String cursorKey = "sync.cursor." + authSession.userId();
                String cursor = playbackPreferences.get(cursorKey, "");
                var pulled = syncCoordinator.pullAndApply(cursor, 100, new com.learnvlc.data.LocalSyncChangeApplier(database, authSession.userId()));
                if (pulled.nextCursor() != null && !pulled.nextCursor().equals(cursor)) playbackPreferences.put(cursorKey, pulled.nextCursor());
                return null;
            }
        };
        task.setOnSucceeded(event -> { syncInFlight = false; status.setText("Sync complete."); });
        task.setOnFailed(event -> { syncInFlight = false; status.setText("Sync will retry: " + task.getException().getMessage()); });
        Thread thread = new Thread(task, "learn-vlc-sync");
        thread.setDaemon(true);
        thread.start();
    }

    private void deleteOwnLearningData() {
        if (privacyRepository == null || authSession == null) { status.setText("Privacy controls are unavailable."); return; }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                "This removes your progress, notes, bookmarks, quiz attempts, watch history, and pending sync changes. Course content and classroom records remain.",
                ButtonType.CANCEL, ButtonType.OK);
        confirmation.setTitle("Delete my learning data");
        confirmation.setHeaderText("Delete personal learning data?");
        if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) return;
        try {
            privacyRepository.deleteOwnLearningData(authSession.userId());
            playbackPreferences.remove("sync.cursor." + authSession.userId());
            lessonProgressPercent.clear(); completedLessons.clear(); completedQuizLessons.clear(); practiceSubmittedLessons.clear();
            refreshLibraryDashboard();
            status.setText("Your personal learning data was deleted.");
        } catch (Exception e) { status.setText("Could not delete learning data: " + e.getMessage()); }
    }

    private boolean authenticate(Stage stage) {
        if (authService == null) {
            feedback.error("Authentication is unavailable because the database could not be opened.", databaseStartupFailure);
            return false;
        }
        try {
            if (!authService.hasUsers()) {
                // Give a fresh install a chance to use hosted Google/Microsoft login
                // before requiring a local bootstrap administrator.
                var hostedLogin = AuthDialog.login(stage, authService);
                if (hostedLogin.isPresent()) { authSession = hostedLogin.get(); authorization.setSession(authSession); status.setText("Signed in as " + authSession.username() + "."); return true; }
                if (!AuthDialog.bootstrapAdmin(stage, authService)) return false;
            }
            var login = AuthDialog.login(stage, authService);
            if (login.isEmpty()) return false;
            authSession = login.get();
            authorization.setSession(authSession);
            status.setText("Signed in as " + authSession.username() + ".");
            return true;
        } catch (Exception e) {
            feedback.error("Could not complete authentication.", e);
            return false;
        }
    }

    private void signOut(Stage stage) {
        if (authSession != null) authSession.invalidate();
        if (playback != null) playback.pause();
        stage.close();
        Platform.exit();
    }

    private boolean screenAllowed(AppScreen screen) {
        return switch (screen) {
            case LIBRARY -> authorization.allowed(Permission.VIEW_LIBRARY);
            case CLASSROOM -> authorization.allowed(Permission.VIEW_LIBRARY);
            case GRADEBOOK -> authorization.allowed(Permission.VIEW_ANALYTICS);
            case WORKSPACE -> authorization.allowed(Permission.AUTHOR_COURSES);
            case ACTIVITY -> authorization.allowed(Permission.VIEW_ANALYTICS);
            case PLAYER -> authorization.allowed(Permission.PLAY_LESSONS);
            case AUTHORING -> authorization.allowed(Permission.AUTHOR_COURSES);
            case ANALYTICS -> authorization.allowed(Permission.VIEW_ANALYTICS);
            case SETTINGS -> authorization.allowed(Permission.VIEW_LIBRARY);
        };
    }

    private boolean require(Permission permission) {
        try {
            authorization.require(permission);
            return true;
        } catch (SecurityException e) {
            feedback.info("This action requires the " + permission.name().toLowerCase().replace('_', ' ') + " permission.");
            return false;
        }
    }

    private void loadLibrary() {
        if (libraryRepository == null) return;
        try {
            var courses = libraryRepository.courses();
            refreshLibraryDashboard();
            if (!courses.isEmpty()) {
                courseSelector.getItems().setAll(courses);
                int selected = 0;
                for (int i = 0; i < courses.size(); i++) if (courses.get(i).id().equals(selectedCourseId)) selected = i;
                courseSelector.getSelectionModel().select(selected);
                loadSelectedCourse();
            }
        } catch (Exception e) { status.setText("Could not load course library: " + e.getMessage()); }
    }

    private void loadSelectedCourse() {
        Course course = courseSelector == null ? null : courseSelector.getSelectionModel().getSelectedItem();
        if (course == null || libraryRepository == null) return;
        selectedCourseId = course.id();
        appState.selectedCourseIdProperty().set(selectedCourseId);
        courseTitle.setText(course.title());
        try {
            updateCourseSummary(course.id());
            moduleSelector.getItems().setAll(libraryRepository.modules(course.id()));
            if (!moduleSelector.getItems().isEmpty()) moduleSelector.getSelectionModel().selectFirst();
            else { lessonList.getItems().clear(); return; }
            loadSelectedModule();
        } catch (Exception e) { status.setText("Could not load course: " + e.getMessage()); }
    }

    private void openAssignedCourse(String courseId) {
        if (courseSelector == null || libraryRepository == null) return;
        try {
            Course course = courseSelector.getItems().stream()
                    .filter(item -> item.id().equals(courseId))
                    .findFirst().orElse(null);
            if (course == null) {
                status.setText("This assigned course is not available in your local library.");
                return;
            }
            courseSelector.getSelectionModel().select(course);
            loadSelectedCourse();
            if (!lessonList.getItems().isEmpty()) {
                lessonList.getSelectionModel().selectFirst();
                currentLesson = lessonList.getSelectionModel().getSelectedItem();
                appState.currentLessonProperty().set(currentLesson);
                updatePlayerHeader();
            }
            showScreen(AppScreen.PLAYER);
        } catch (Exception e) { status.setText("Could not open assigned course: " + e.getMessage()); }
    }

    private void loadSelectedModule() {
        Module module = moduleSelector == null ? null : moduleSelector.getSelectionModel().getSelectedItem();
        if (module == null || libraryRepository == null) return;
        try {
            currentLesson = null;
            appState.currentLessonProperty().set(null);
            moduleLessons = libraryRepository.lessons(module.id());
            lessonList.getItems().setAll(moduleLessons);
            refreshLessonStatusCache();
            applyLessonFilter();
            updatePlayerHeader();
        } catch (Exception e) { status.setText("Could not load module: " + e.getMessage()); }
    }

    private void openSelectedLesson(Stage stage) {
        Lesson lesson = lessonList.getSelectionModel().getSelectedItem();
        if (lesson == null) return;
        currentLesson = lesson;
        appState.currentLessonProperty().set(lesson);
        appState.screenProperty().set(AppScreen.PLAYER);
        if (navigator != null) navigator.show(AppScreen.PLAYER);
        refreshAnnotations();
        loadTranscript();
        if (!lesson.videoPath().isBlank() && new File(lesson.videoPath()).exists()) {
            openVideo(new File(lesson.videoPath()));
        } else {
            chooseVideo(stage);
        }
    }

    private void navigateLesson(Stage stage, int direction) {
        if (lessonList == null || lessonList.getItems().isEmpty()) return;
        int currentIndex = lessonList.getSelectionModel().getSelectedIndex();
        int nextIndex = currentIndex < 0 ? (direction > 0 ? 0 : lessonList.getItems().size() - 1) : currentIndex + direction;
        if (nextIndex < 0 || nextIndex >= lessonList.getItems().size()) return;
        lessonList.getSelectionModel().select(nextIndex);
        openSelectedLesson(stage);
    }

    private void updatePlayerHeader() {
        if (playerLessonTitle == null || playerLessonMeta == null) return;
        if (currentLesson == null) {
            playerLessonTitle.setText("Choose a lesson to begin");
            playerLessonMeta.setText("Select a lesson from the course outline.");
            if (previousLessonButton != null) previousLessonButton.setDisable(true);
            if (nextLessonButton != null) nextLessonButton.setDisable(true);
            return;
        }
        playerLessonTitle.setText(currentLesson.title());
        int index = lessonList == null ? -1 : lessonList.getSelectionModel().getSelectedIndex();
        int total = lessonList == null ? 0 : lessonList.getItems().size();
        int progress = lessonProgressPercent.getOrDefault(currentLesson.id(), 0);
        playerLessonMeta.setText((index < 0 ? "Lesson" : "Lesson " + (index + 1) + " of " + total)
                + "  ·  " + progress + "% watched");
        if (previousLessonButton != null) previousLessonButton.setDisable(index <= 0);
        if (nextLessonButton != null) nextLessonButton.setDisable(index < 0 || index >= total - 1);
    }

    private void chooseVideo(Stage stage) {
        if (playback == null) {
            status.setText("VLC is not connected yet. Install VLC and restart the app.");
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Open course video");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(
                "Video files", "*.mp4", "*.mkv", "*.avi", "*.mov", "*.webm"));
        File file = chooser.showOpenDialog(stage);
        if (file != null) {
            if (currentLesson == null && !lessonList.getItems().isEmpty()) currentLesson = lessonList.getItems().get(0);
            if (currentLesson != null && libraryRepository != null) {
                try { libraryRepository.setVideoPath(currentLesson.id(), file.getAbsolutePath()); }
                catch (Exception e) { status.setText("Could not save lesson video: " + e.getMessage()); }
            }
            openVideo(file);
        }
    }

    private void openVideo(File file) {
        if (playback == null) {
            status.setText("VLC is not connected yet. Install VLC and restart the app.");
            return;
        }
        if (currentLesson == null) currentLesson = new Lesson("adhoc", "adhoc", file.getName(), file.getAbsolutePath(), 0);
        updatePlayerHeader();
        speedSelector.setValue(playbackPreferences.getDouble("speed." + currentLesson.id(), 1.0));
        currentVideoPath = file.getAbsolutePath();
        lastAnalyticsTimeMs = -1;
        promptedRecallQuestions.clear();
        loadCurrentQuizQuestions();
        playback.open(file);
        restoreProgress();
        refreshAnnotations();
        loadTranscript();
        timeline.setDisable(false);
        status.setText("Playing: " + file.getName());
    }

    private void restoreProgress() {
        try {
            if (progressRepository == null || currentLesson == null) return;
            progressRepository.find(currentLesson.id()).ifPresent(progress -> {
                if (progress.videoPath().equals(currentVideoPath) && progress.positionMs() > 0) {
                    Platform.runLater(() -> {
                        playback.pause();
                        ButtonType resume = new ButtonType("Resume");
                        ButtonType restart = new ButtonType("Start over");
                        Alert choice = new Alert(Alert.AlertType.CONFIRMATION,
                                "You watched " + progress.percent() + "% of this lesson.", resume, restart);
                        choice.setTitle("Continue lesson");
                        choice.setHeaderText("Continue where you left off?");
                        choice.setContentText("Saved position: " + formatTime(progress.positionMs()));
                        choice.getDialogPane().setMinWidth(360);
                        ButtonType selected = choice.showAndWait().orElse(resume);
                        if (selected == restart) {
                            playback.seekTo(0);
                            status.setText("Lesson restarted.");
                        } else {
                            playback.seekTo(progress.positionMs());
                            status.setText("Resuming at " + formatTime(progress.positionMs()));
                        }
                        playback.play();
                    });
                }
            });
        } catch (Exception e) { status.setText("Could not load saved progress: " + e.getMessage()); }
    }

    private void updateProgress() {
        if (authSession != null && !authSession.isValid()) {
            if (playback != null && playback.isPlaying()) playback.pause();
            status.setText("Your session expired. Restart Learn VLC to sign in again.");
            return;
        }
        if (playback == null || currentVideoPath == null) return;
        long current = playback.currentTimeMs();
        long duration = playback.durationMs();
        if (duration > 0) {
            maybeTriggerRecall(current);
            if (analyticsRepository != null && currentLesson != null && lastAnalyticsTimeMs >= 0
                    && current > lastAnalyticsTimeMs && current - lastAnalyticsTimeMs <= 10_000) {
                try { analyticsRepository.recordWatch(currentLesson.id(), current - lastAnalyticsTimeMs); }
                catch (Exception ignored) { }
            }
            lastAnalyticsTimeMs = current;
            timeline.setMax(duration);
            timeline.setValue(Math.min(current, duration));
            timeLabel.setText(formatTime(current) + " / " + formatTime(duration));
            highlightTranscript(current);
            if (progressRepository == null || currentLesson == null) return;
            try {
                progressRepository.save(new LessonProgress(currentLesson.id(), currentVideoPath, current, duration));
                lessonProgressPercent.put(currentLesson.id(), new LessonProgress(currentLesson.id(), currentVideoPath, current, duration).percent());
                refreshLessonStatusCache();
                applyLessonFilter();
                updatePlayerHeader();
                updateCourseSummary(selectedCourseId);
            }
            catch (Exception e) { status.setText("Could not save progress: " + e.getMessage()); }
        }
    }

    private void addBookmark() {
        if (annotationRepository == null || currentLesson == null) {
            status.setText("Select a lesson before adding a bookmark.");
            return;
        }
        TextInputDialog dialog = new TextInputDialog("Bookmark at " + formatTime(playback == null ? 0 : playback.currentTimeMs()));
        dialog.setTitle("Add bookmark");
        dialog.setHeaderText("Name this moment in the lesson");
        dialog.setContentText("Label:");
        dialog.showAndWait().ifPresent(label -> {
            try {
                annotationRepository.addBookmark(currentLesson.id(), playback == null ? 0 : playback.currentTimeMs(), label);
                refreshAnnotations();
                status.setText("Bookmark saved.");
            } catch (Exception e) { status.setText("Could not save bookmark: " + e.getMessage()); }
        });
    }

    private void showQuiz() {
        if (quizRepository == null || currentLesson == null) {
            status.setText("Select a lesson before starting its quiz.");
            return;
        }
        try {
            List<QuizQuestion> questions = quizRepository.questions(currentLesson.id());
            if (questions.isEmpty()) {
                status.setText("This lesson has no quiz yet.");
                return;
            }
            List<ToggleGroup> groups = new ArrayList<>();
            VBox content = new VBox(14);
            for (int questionIndex = 0; questionIndex < questions.size(); questionIndex++) {
                QuizQuestion question = questions.get(questionIndex);
                ToggleGroup group = new ToggleGroup();
                groups.add(group);
                VBox questionBox = new VBox(6, new Label((questionIndex + 1) + ". " + question.prompt()));
                for (int optionIndex = 0; optionIndex < question.options().size(); optionIndex++) {
                    RadioButton option = new RadioButton(question.options().get(optionIndex));
                    option.setUserData(optionIndex);
                    option.setToggleGroup(group);
                    questionBox.getChildren().add(option);
                }
                content.getChildren().add(questionBox);
            }
            Alert dialog = new Alert(Alert.AlertType.CONFIRMATION);
            dialog.setTitle("Lesson quiz");
            dialog.setHeaderText(questions.size() + " question" + (questions.size() == 1 ? "" : "s"));
            dialog.getDialogPane().setContent(content);
            dialog.showAndWait().ifPresent(result -> {
                if (result != javafx.scene.control.ButtonType.OK) return;
                if (groups.stream().anyMatch(group -> group.getSelectedToggle() == null)) {
                    status.setText("Answer every question first.");
                    return;
                }
                try {
                    int correctAnswers = 0;
                    for (int i = 0; i < questions.size(); i++) {
                        int selected = (int) groups.get(i).getSelectedToggle().getUserData();
                        boolean correct = selected == questions.get(i).correctOption();
                        if (correct) correctAnswers++;
                        quizRepository.recordAttempt(questions.get(i).id(), selected, correct);
                    }
                    refreshLessonStatusCache();
                    applyLessonFilter();
                    updateCourseSummary(selectedCourseId);
                    status.setText(correctAnswers == questions.size()
                            ? "Perfect score — lesson quiz completed."
                            : correctAnswers + "/" + questions.size() + " correct. Try again for completion.");
                } catch (Exception e) { status.setText("Could not save quiz attempt: " + e.getMessage()); }
            });
        } catch (Exception e) { status.setText("Could not load quiz: " + e.getMessage()); }
    }

    private void showPractice() {
        if (practiceRepository == null || currentLesson == null) { status.setText("Select a lesson before starting practice."); return; }
        try {
            var prompt = practiceRepository.prompt(currentLesson.id());
            if (prompt.isEmpty()) { status.setText("This lesson has no practical assignment yet."); return; }
            var existingWork = practiceRepository.ownWork(currentLesson.id());
            TextArea response = new TextArea(existingWork.map(com.learnvlc.model.PracticeSubmission::response).orElse(""));
            response.setPromptText("Describe what you created, solved, or demonstrated..."); response.setWrapText(true); response.setPrefRowCount(8);
            String returnedFeedback = existingWork.map(com.learnvlc.model.PracticeSubmission::feedback).orElse(null);
            VBox content = new VBox(10, new Label(prompt.get()), response);
            if (returnedFeedback != null && !returnedFeedback.isBlank()) content.getChildren().add(new Label("Teacher feedback:\n" + returnedFeedback));
            Alert dialog = new Alert(Alert.AlertType.CONFIRMATION); dialog.setTitle("Lesson practice"); dialog.setHeaderText("Apply what you learned"); dialog.getDialogPane().setContent(content); dialog.getDialogPane().setMinWidth(520);
            dialog.showAndWait().ifPresent(result -> { if (result != ButtonType.OK) return; try { practiceRepository.submit(currentLesson.id(), response.getText()); status.setText("Practice submission saved."); } catch (Exception e) { status.setText("Could not save practice submission: " + e.getMessage()); } });
        } catch (Exception e) { status.setText("Could not load practice assignment: " + e.getMessage()); }
    }

    private void loadCurrentQuizQuestions() {
        currentQuizQuestions = new ArrayList<>();
        if (quizRepository == null || currentLesson == null) return;
        try { currentQuizQuestions = quizRepository.questions(currentLesson.id()); }
        catch (Exception e) { status.setText("Could not load active-recall questions: " + e.getMessage()); }
    }

    private void maybeTriggerRecall(long currentMs) {
        for (QuizQuestion question : currentQuizQuestions) {
            if (question.timeMs() <= 0 || currentMs < question.timeMs() || promptedRecallQuestions.contains(question.id())) continue;
            promptedRecallQuestions.add(question.id());
            if (playback != null) playback.pause();
            Platform.runLater(() -> showTimedQuestion(question));
            break;
        }
    }

    private void showTimedQuestion(QuizQuestion question) {
        ToggleGroup group = new ToggleGroup();
        VBox content = new VBox(8, new Label(question.prompt()));
        for (int i = 0; i < question.options().size(); i++) {
            RadioButton option = new RadioButton(question.options().get(i));
            option.setUserData(i); option.setToggleGroup(group); content.getChildren().add(option);
        }
        Alert dialog = new Alert(Alert.AlertType.CONFIRMATION);
        dialog.setTitle("Recall check");
        dialog.setHeaderText("Pause and recall");
        dialog.getDialogPane().setContent(content);
        dialog.showAndWait().ifPresent(result -> {
            if (result != ButtonType.OK || group.getSelectedToggle() == null) {
                status.setText("Recall check skipped.");
                if (playback != null) playback.play();
                return;
            }
            int selected = (int) group.getSelectedToggle().getUserData();
            boolean correct = selected == question.correctOption();
            javafx.scene.control.ChoiceDialog<Integer> confidenceDialog = new javafx.scene.control.ChoiceDialog<>(3, List.of(1, 2, 3, 4, 5));
            confidenceDialog.setTitle("Confidence check");
            confidenceDialog.setHeaderText("How confident were you before seeing the answer?");
            confidenceDialog.setContentText("1 = guessing   ·   5 = completely certain");
            int confidence = confidenceDialog.showAndWait().orElse(3);
            try {
                quizRepository.recordAttempt(question.id(), selected, correct, confidence);
                refreshLessonStatusCache();
                applyLessonFilter();
                updateCourseSummary(selectedCourseId);
                Alert feedbackDialog = new Alert(correct ? Alert.AlertType.INFORMATION : Alert.AlertType.WARNING);
                feedbackDialog.setTitle(correct ? "Correct recall" : "Review this section");
                feedbackDialog.setHeaderText(correct ? "Nice work — you remembered it." : "Not quite yet.");
                feedbackDialog.setContentText(correct
                        ? "Keep going. You can revisit this question during review."
                        : "Correct answer: " + question.options().get(question.correctOption()) + "\n\nReplay this section later and try the question again.");
                feedbackDialog.showAndWait();
                status.setText((correct ? "Correct recall." : "Review this section later.") + " Confidence recorded: " + confidence + "/5.");
            } catch (Exception e) { status.setText("Could not save recall answer: " + e.getMessage()); }
            if (playback != null) playback.play();
        });
    }

    private void addNote() { addNote(""); }

    private void addNote(String initialText) {
        if (annotationRepository == null || currentLesson == null) {
            status.setText("Select a lesson before adding a note.");
            return;
        }
        TextInputDialog dialog = new TextInputDialog(initialText);
        dialog.setTitle("Add lesson note");
        dialog.setHeaderText("Write a note for this moment");
        dialog.setContentText("Note:");
        dialog.showAndWait().ifPresent(text -> {
            try {
                annotationRepository.addNote(currentLesson.id(), playback == null ? 0 : playback.currentTimeMs(), text);
                refreshAnnotations();
                status.setText("Note saved.");
            } catch (IllegalArgumentException e) { status.setText(e.getMessage()); }
            catch (Exception e) { status.setText("Could not save note: " + e.getMessage()); }
        });
    }

    private void refreshAnnotations() {
        if (bookmarkList == null || noteList == null || annotationRepository == null || currentLesson == null) return;
        try {
            bookmarkList.getItems().setAll(annotationRepository.bookmarks(currentLesson.id()));
            noteList.getItems().setAll(annotationRepository.notes(currentLesson.id()));
            var events = new ArrayList<StudyEvent>();
            annotationRepository.bookmarks(currentLesson.id()).forEach(item -> events.add(new StudyEvent(item.timeMs(), "bookmark", item.label())));
            annotationRepository.notes(currentLesson.id()).forEach(item -> events.add(new StudyEvent(item.timeMs(), "note", item.text())));
            events.sort(java.util.Comparator.comparingLong(StudyEvent::timeMs));
            timelineList.getItems().setAll(events);
        } catch (Exception e) { status.setText("Could not load lesson annotations: " + e.getMessage()); }
    }

    private void seekToSelectedBookmark() {
        Bookmark selected = bookmarkList.getSelectionModel().getSelectedItem();
        if (selected != null && playback != null) playback.seekTo(selected.timeMs());
    }

    private void deleteBookmark(Bookmark bookmark) {
        try {
            annotationRepository.deleteBookmark(bookmark.id());
            refreshAnnotations();
            status.setText("Bookmark deleted.");
        } catch (Exception e) { status.setText("Could not delete bookmark: " + e.getMessage()); }
    }

    private void seekToSelectedNote() {
        LessonNote selected = noteList.getSelectionModel().getSelectedItem();
        if (selected != null && playback != null) playback.seekTo(selected.timeMs());
    }

    private void deleteNote(LessonNote note) {
        try {
            annotationRepository.deleteNote(note.id());
            refreshAnnotations();
            status.setText("Note deleted.");
        } catch (Exception e) { status.setText("Could not delete note: " + e.getMessage()); }
    }

    private void editSelectedNote() {
        LessonNote note = noteList.getSelectionModel().getSelectedItem();
        if (note == null) return;
        TextInputDialog dialog = new TextInputDialog(note.text());
        dialog.setTitle("Edit lesson note");
        dialog.setHeaderText("Update your note at " + formatTime(note.timeMs()));
        dialog.setContentText("Note:");
        dialog.showAndWait().ifPresent(text -> {
            try {
                annotationRepository.updateNote(note.id(), text);
                refreshAnnotations();
                status.setText("Note updated.");
            } catch (IllegalArgumentException e) { status.setText(e.getMessage()); }
            catch (Exception e) { status.setText("Could not update note: " + e.getMessage()); }
        });
    }

    private void seekToSelectedTimelineEvent() {
        StudyEvent selected = timelineList.getSelectionModel().getSelectedItem();
        if (selected != null && playback != null) playback.seekTo(selected.timeMs());
    }

    private void importTranscript(Stage stage) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Import transcript");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Transcript files", "*.vtt", "*.srt"));
        File file = chooser.showOpenDialog(stage);
        if (file == null) return;
        try {
            if (currentLesson == null || transcriptRepository == null) {
                status.setText("Select a lesson before importing a transcript.");
                return;
            }
            transcriptCues = file.getName().toLowerCase().endsWith(".srt")
                    ? SubRipParser.parse(file.toPath())
                    : WebVttParser.parse(file.toPath());
            transcriptRepository.replace(currentLesson.id(), transcriptCues);
            renderTranscript(transcriptSearch == null ? "" : transcriptSearch.getText());
            status.setText("Imported " + transcriptCues.size() + " transcript cues.");
        } catch (Exception e) { status.setText("Could not import transcript: " + e.getMessage()); }
    }

    private void showEnvironmentCheck() {
        if (!require(Permission.MANAGE_SETTINGS)) return;
        Alert dialog = new Alert(Alert.AlertType.INFORMATION);
        dialog.setTitle("Learn VLC setup check");
        dialog.setHeaderText("Environment diagnostics");
        dialog.setContentText(String.join("\n", EnvironmentDiagnostics.run()));
        dialog.showAndWait();
    }

    private void showAnalytics() {
        if (!require(Permission.VIEW_ANALYTICS)) return;
        if (analyticsRepository == null) { status.setText("Analytics are not available."); return; }
        try {
            Alert dialog = new Alert(Alert.AlertType.INFORMATION);
            dialog.setTitle("Learning analytics");
            dialog.setHeaderText("Your learning activity");
            dialog.setContentText("Watched time: " + analyticsRepository.watchedMinutes() + " minutes\n"
                    + "Completed lessons: " + analyticsRepository.completedLessons() + "\n"
                    + "Quiz accuracy: " + analyticsRepository.quizAccuracyPercent() + "%\n\n"
                    + "Recommended review:\n" + String.join("\n", analyticsRepository.reviewRecommendations()));
            dialog.showAndWait();
        } catch (Exception e) { status.setText("Could not load analytics: " + e.getMessage()); }
    }

    private void restoreBackup(Stage stage) {
        if (!require(Permission.MANAGE_SETTINGS)) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Restore Learn VLC backup");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Learn VLC backups", "*.db", "*.zip"));
        File backup = chooser.showOpenDialog(stage);
        if (backup == null) return;
        if (!feedback.confirm("Confirm restore", "Restore this backup? Current learning data will be replaced.")) return;
        try {
            if (database != null) database.close();
            Path target = Path.of(System.getProperty("user.home"), ".learn-vlc", "learning.db");
            if (backup.getName().toLowerCase().endsWith(".zip")) LibraryArchiveService.restoreArchive(backup.toPath(), target);
            else DatabaseBackupService.restore(backup.toPath(), target);
            initialiseDatabase();
            selectedCourseId = null;
            appState.selectedCourseIdProperty().set(null);
            loadLibrary();
            status.setText("Backup restored successfully.");
        } catch (Exception e) { status.setText("Could not restore backup: " + e.getMessage()); }
    }

    private void exportLibrary(Stage stage) {
        if (!require(Permission.EXPORT_LIBRARY)) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Learn VLC library");
        chooser.setInitialFileName("learn-vlc-library.zip");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Learn VLC archive", "*.zip"));
        File destination = chooser.showSaveDialog(stage);
        if (destination == null) return;
        try {
            LibraryArchiveService.exportArchive(Database.databasePath(), destination.toPath());
            status.setText("Library exported successfully.");
        } catch (Exception e) { status.setText("Could not export library: " + e.getMessage()); }
    }

    private void importCourseFolder(Stage stage) {
        if (!require(Permission.AUTHOR_COURSES)) return;
        if (libraryRepository == null) {
            status.setText("Course library is not available.");
            return;
        }
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Import course folder");
        File folder = chooser.showDialog(stage);
        if (folder == null) return;
        try {
            File manifest = new File(folder, "course.json");
            if (manifest.isFile()) {
                CourseManifestImporter importer = new CourseManifestImporter(libraryRepository, transcriptRepository, quizRepository);
                CourseImportPreview preview = importer.preview(manifest.toPath());
                Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION,
                        "Import " + preview.lessonCount() + " lessons across " + preview.moduleCount() + " modules?",
                        ButtonType.CANCEL, ButtonType.OK);
                confirmation.setTitle("Preview course import");
                confirmation.setHeaderText(preview.title());
                confirmation.setContentText("Transcripts: " + preview.transcriptCount() + "\nQuiz questions: " + preview.questionCount()
                        + "\n\nLearn VLC will validate all referenced files before importing.");
                if (confirmation.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
                    status.setText("Course import cancelled.");
                    return;
                }
                selectedCourseId = importer.importManifest(manifest.toPath());
                recordActivity("COURSE_UPDATED", selectedCourseId, "Course content imported from manifest.");
                appState.selectedCourseIdProperty().set(selectedCourseId);
                currentLesson = null;
                appState.currentLessonProperty().set(null);
                loadLibrary();
                status.setText("Imported manifest course: " + folder.getName() + ".");
                return;
            }
            List<java.nio.file.Path> videos;
            try (var files = Files.list(folder.toPath())) {
                videos = files.filter(Files::isRegularFile)
                        .filter(path -> isVideoFile(path.getFileName().toString()))
                        .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase()))
                        .toList();
            }
            if (videos.isEmpty()) {
                status.setText("No supported video files found in that folder.");
                return;
            }
            String courseId = libraryRepository.createCourse(folder.getName(), "Imported local course");
            String moduleId = libraryRepository.createModule(courseId, "Module 1", 1);
            for (int i = 0; i < videos.size(); i++) {
                var video = videos.get(i);
                String title = video.getFileName().toString().replaceFirst("\\.[^.]+$", "");
                libraryRepository.createLesson(moduleId, title, video.toAbsolutePath().toString(), i + 1);
            }
            selectedCourseId = courseId;
            recordActivity("COURSE_UPDATED", selectedCourseId, "Course content imported from folder.");
            appState.selectedCourseIdProperty().set(selectedCourseId);
            currentLesson = null;
            appState.currentLessonProperty().set(null);
            loadLibrary();
            status.setText("Imported " + videos.size() + " lessons from " + folder.getName() + ".");
        } catch (Exception e) { status.setText("Could not import course: " + e.getMessage()); }
    }

    private static boolean isVideoFile(String name) {
        String lower = name.toLowerCase();
        return lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".avi")
                || lower.endsWith(".mov") || lower.endsWith(".webm");
    }

    private void recordActivity(String type, String courseId, String details) {
        if (activityRepository == null || authSession == null) return;
        try { activityRepository.record(type, null, courseId, authSession.userId(), null, details); }
        catch (Exception ignored) { }
    }

    private void loadTranscript() {
        if (transcriptRepository == null || transcriptList == null || currentLesson == null) return;
        try {
            transcriptCues = transcriptRepository.find(currentLesson.id());
            renderTranscript(transcriptSearch == null ? "" : transcriptSearch.getText());
        } catch (Exception e) { status.setText("Could not load transcript: " + e.getMessage()); }
    }

    private void renderTranscript(String query) {
        if (transcriptList == null) return;
        String normalized = query == null ? "" : query.trim().toLowerCase();
        transcriptList.getItems().setAll(transcriptCues.stream()
                .filter(cue -> normalized.isEmpty() || cue.text().toLowerCase().contains(normalized))
                .toList());
    }

    private void highlightTranscript(long timeMs) {
        if (transcriptList == null) return;
        for (int i = 0; i < transcriptList.getItems().size(); i++) {
            if (transcriptList.getItems().get(i).contains(timeMs)) {
                transcriptList.getSelectionModel().select(i);
                transcriptList.scrollTo(i);
                break;
            }
        }
    }

    /** Keeps the learning screen usable when the window is narrower than the desktop default. */
    private void updatePlayerLayout(double width) {
        if (learningSidebar == null || annotationPane == null) return;
        boolean showAnnotations = width >= 1180 && !focusMode;
        boolean showLearning = width >= 900 && !focusMode;
        annotationPane.setVisible(showAnnotations);
        annotationPane.setManaged(showAnnotations);
        learningSidebar.setVisible(showLearning);
        learningSidebar.setManaged(showLearning);
    }

    private void seekToSelectedCue() {
        TranscriptCue selected = transcriptList.getSelectionModel().getSelectedItem();
        if (selected != null && playback != null) playback.seekTo(selected.startMs());
    }

    private void seekRelative(long deltaMs) {
        if (playback == null) return;
        long target = Math.max(0, playback.currentTimeMs() + deltaMs);
        playback.seekTo(target);
    }

    private void toggleFocusMode() {
        focusMode = !focusMode;
        appState.focusModeProperty().set(focusMode);
        updatePlayerLayout(mainRoot == null || mainRoot.getScene() == null ? 1100 : mainRoot.getScene().getWindow().getWidth());
        status.setText(focusMode ? "Focus mode enabled." : "Focus mode disabled.");
    }

    private void showShortcuts() {
        Alert dialog = new Alert(Alert.AlertType.INFORMATION);
        dialog.setTitle("Keyboard shortcuts");
        dialog.setHeaderText("Learn VLC shortcuts");
        dialog.setContentText("B  Add a bookmark\nN  Add a note\nEnter  Open the selected transcript cue\nCtrl/Cmd+C  Copy the selected transcript cue\nDelete  Remove the selected bookmark or note");
        dialog.showAndWait();
    }

    private void copySelectedCue() {
        TranscriptCue selected = transcriptList == null ? null : transcriptList.getSelectionModel().getSelectedItem();
        if (selected == null) { status.setText("Select a transcript cue first."); return; }
        ClipboardContent content = new ClipboardContent();
        content.putString(selected.text());
        Clipboard.getSystemClipboard().setContent(content);
        status.setText("Transcript cue copied.");
    }

    private void noteFromSelectedCue() {
        TranscriptCue selected = transcriptList == null ? null : transcriptList.getSelectionModel().getSelectedItem();
        if (selected == null) { status.setText("Select a transcript cue first."); return; }
        if (playback != null) playback.seekTo(selected.startMs());
        addNote(selected.text());
    }

    private void refreshLessonStatusCache() {
        if (progressRepository == null || quizRepository == null) return;
        lessonProgressPercent.clear();
        completedQuizLessons.clear();
        lessonsWithQuiz.clear();
        practiceSubmittedLessons.clear();
        if (completionRepository != null) {
            try {
                completedLessons.clear();
                completedLessons.addAll(completionRepository.completedLessonIds());
            } catch (Exception e) { status.setText("Could not load completion state: " + e.getMessage()); }
        }
        for (Lesson lesson : moduleLessons) {
            try {
                progressRepository.find(lesson.id()).ifPresent(progress -> lessonProgressPercent.put(lesson.id(), progress.percent()));
                if (!quizRepository.questions(lesson.id()).isEmpty()) lessonsWithQuiz.add(lesson.id());
                if (quizRepository.isComplete(lesson.id())) completedQuizLessons.add(lesson.id());
                if (practiceRepository != null && practiceRepository.prompt(lesson.id()).isPresent()
                        && practiceRepository.ownWork(lesson.id()).isPresent()) practiceSubmittedLessons.add(lesson.id());
                int progress = lessonProgressPercent.getOrDefault(lesson.id(), 0);
                if (progress >= 90 && (!lessonsWithQuiz.contains(lesson.id()) || completedQuizLessons.contains(lesson.id()))) {
                    completionRepository.markComplete(lesson.id());
                    completedLessons.add(lesson.id());
                }
            } catch (Exception e) { status.setText("Could not load lesson progress: " + e.getMessage()); }
        }
    }

    private String masteryLabel(Lesson lesson) {
        int progress = lessonProgressPercent.getOrDefault(lesson.id(), 0);
        boolean complete = completedLessons.contains(lesson.id());
        boolean hasPractice = false;
        try { hasPractice = practiceRepository != null && practiceRepository.prompt(lesson.id()).isPresent(); }
        catch (Exception ignored) { }
        if (complete && (!hasPractice || practiceSubmittedLessons.contains(lesson.id()))) return "Mastered";
        if (complete && hasPractice) return "Ready to demonstrate";
        if (progress >= 50) return "Practicing (" + progress + "% watched)";
        if (progress > 0) return "In progress (" + progress + "% watched)";
        return "Not started";
    }

    private void applyLessonFilter() {
        if (lessonList == null || lessonFilter == null) return;
        String filter = lessonFilter.getValue();
        lessonList.getItems().setAll(moduleLessons.stream().filter(lesson -> switch (filter) {
            case "In progress" -> lessonProgressPercent.getOrDefault(lesson.id(), 0) > 0
                    && !completedLessons.contains(lesson.id());
            case "Completed" -> completedLessons.contains(lesson.id());
            default -> true;
        }).toList());
        lessonList.refresh();
    }

    private void updateCourseSummary(String courseId) {
        if (courseId == null || libraryRepository == null || courseProgress == null) return;
        try {
            courseProgress.setText(libraryRepository.courseProgressPercent(courseId) + "% watched  ·  "
                    + libraryRepository.courseQuizProgressPercent(courseId) + "% quiz complete");
        } catch (Exception e) { status.setText("Could not load course progress: " + e.getMessage()); }
    }

    private static String formatTime(long milliseconds) {
        long seconds = Math.max(0, milliseconds / 1000);
        return String.format("%02d:%02d", seconds / 60, seconds % 60);
    }

    @Override
    public void stop() {
        if (progressTimer != null) progressTimer.stop();
        if (syncTimer != null) syncTimer.stop();
        updateProgress();
        if (playback != null) playback.close();
        if (database != null) try { database.close(); } catch (Exception ignored) { }
        Platform.exit();
    }

    public static void main(String[] args) {
        launch(args);
    }
}
