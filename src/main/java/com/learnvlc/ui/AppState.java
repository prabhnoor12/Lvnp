package com.learnvlc.ui;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.beans.property.SimpleObjectProperty;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.property.StringProperty;

import com.learnvlc.model.Lesson;

/** Shared UI state. Screens can observe this instead of reaching into the application class. */
public final class AppState {
    private final StringProperty selectedCourseId = new SimpleStringProperty();
    private final SimpleObjectProperty<Lesson> currentLesson = new SimpleObjectProperty<>();
    private final SimpleObjectProperty<AppScreen> screen = new SimpleObjectProperty<>(AppScreen.LIBRARY);
    private final BooleanProperty focusMode = new SimpleBooleanProperty();

    public StringProperty selectedCourseIdProperty() { return selectedCourseId; }
    public SimpleObjectProperty<Lesson> currentLessonProperty() { return currentLesson; }
    public SimpleObjectProperty<AppScreen> screenProperty() { return screen; }
    public BooleanProperty focusModeProperty() { return focusMode; }
}
