package com.learnvlc.auth;

import com.learnvlc.data.CourseWorkspaceRepository;
import com.learnvlc.data.CourseLibraryRepository;
import com.learnvlc.data.QuizRepository;
import com.learnvlc.data.PracticeRepository;
import com.learnvlc.model.PracticeSubmission;
import com.learnvlc.model.CourseStatus;
import com.learnvlc.model.CourseVersion;
import com.learnvlc.model.WorkspaceCourse;
import com.learnvlc.model.Module;
import com.learnvlc.model.Lesson;
import com.learnvlc.model.QuizQuestion;

import java.sql.SQLException;
import java.util.List;

public final class CourseWorkspaceService {
    private final CourseWorkspaceRepository repository;
    private final CourseLibraryRepository library;
    private final QuizRepository quizzes;
    private final PracticeRepository practice;
    private final AuthorizationService authorization;
    private final AuthSession session;

    public CourseWorkspaceService(CourseWorkspaceRepository repository, CourseLibraryRepository library, QuizRepository quizzes, PracticeRepository practice, AuthorizationService authorization, AuthSession session) {
        this.repository = repository; this.library = library; this.quizzes = quizzes; this.practice = practice; this.authorization = authorization; this.session = session;
    }

    public List<WorkspaceCourse> courses(String search, String folderId, String tag) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        return repository.courses(search, folderId, tag);
    }

    public List<String[]> folders() throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return repository.folders(); }
    public void createFolder(String name) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.createFolder(name, session.userId()); }
    public void setFolder(String courseId, String folderId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.setFolder(courseId, folderId, session.userId()); }
    public void setStatus(String courseId, CourseStatus status) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.setStatus(courseId, status, session.userId()); }
    public void updateMetadata(String courseId, String title, String description) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.updateMetadata(courseId, title, description, session.userId()); }
    public List<Module> modules(String courseId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return library.modules(courseId); }
    public String createModule(String courseId, String title, int order) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return library.createModule(courseId, title, order); }
    public String createLesson(String moduleId, String title, String videoPath, int order) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return library.createLesson(moduleId, title, videoPath, order); }
    public List<Lesson> lessons(String moduleId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return library.lessons(moduleId); }
    public long addQuizQuestion(String lessonId, long timeMs, String prompt, List<String> options, int correctOption) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        return quizzes.addQuestion(lessonId, timeMs, prompt, options, correctOption);
    }
    public void setPracticePrompt(String lessonId, String prompt) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); practice.setPrompt(lessonId, prompt); }
    public List<PracticeSubmission> practiceSubmissions(String lessonId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return practice.submissions(lessonId); }
    public void savePracticeFeedback(String lessonId, String studentId, String feedback, Integer score) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); practice.saveFeedback(lessonId, studentId, feedback, score); }
    public void addTag(String courseId, String tag) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.addTag(courseId, tag, session.userId()); }
    public void claimOwnership(String courseId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.claimOwnership(courseId, session.userId()); }
    public List<CourseVersion> versions(String courseId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); return repository.versions(courseId); }
    public void rollback(String versionId) throws SQLException { authorization.require(Permission.AUTHOR_COURSES); repository.rollback(versionId, session.userId()); }
}
