package com.learnvlc.auth;

import com.learnvlc.data.ClassroomRepository;
import com.learnvlc.model.Classroom;
import com.learnvlc.model.ClassroomAssignment;
import com.learnvlc.model.ClassroomStudent;
import com.learnvlc.model.AssignmentFeedback;
import com.learnvlc.model.GradebookRow;
import com.learnvlc.model.ClassroomAnnouncement;
import com.learnvlc.model.ClassroomRole;
import com.learnvlc.model.ClassroomMember;
import com.learnvlc.model.FeedbackHistory;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.Optional;

/** Authorization-aware classroom application service. UI code does not bypass these checks. */
public final class ClassroomService {
    private final ClassroomRepository repository;
    private final AuthorizationService authorization;
    private final AuthSession session;

    public ClassroomService(ClassroomRepository repository, AuthorizationService authorization, AuthSession session) {
        this.repository = repository; this.authorization = authorization; this.session = session;
    }

    public List<Classroom> classrooms() throws SQLException {
        authorization.require(Permission.VIEW_LIBRARY);
        return repository.classroomsForUser(session.userId());
    }

    public Classroom join(String code) throws SQLException {
        authorization.require(Permission.VIEW_LIBRARY);
        return repository.joinByCode(code, session.userId());
    }

    public Classroom create(String name, String courseId) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        return repository.createClassroom(name, courseId, session.userId());
    }

    public List<ClassroomAssignment> assignments(String classroomId) throws SQLException {
        authorization.require(Permission.VIEW_LIBRARY);
        repository.assertMember(classroomId, session.userId());
        return repository.assignments(classroomId);
    }

    public ClassroomAssignment assign(String classroomId, String title, String courseId, Instant dueAt, boolean required) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        return repository.createAssignment(classroomId, title, courseId, dueAt, required, session.userId());
    }

    public void complete(String assignmentId) throws SQLException {
        authorization.require(Permission.PLAY_LESSONS);
        repository.markAssignmentComplete(assignmentId, session.userId());
    }

    public Set<String> completed(String classroomId) throws SQLException {
        authorization.require(Permission.PLAY_LESSONS);
        repository.assertMember(classroomId, session.userId());
        return repository.completedAssignments(classroomId, session.userId());
    }

    public String teacherSummary(String classroomId) throws SQLException {
        authorization.require(Permission.VIEW_ANALYTICS);
        repository.assertTeacher(classroomId, session.userId());
        Integer average = repository.averageScore(classroomId);
        return repository.studentCount(classroomId) + " students · " + repository.assignmentCount(classroomId)
                + " assignments · " + repository.completionPercent(classroomId) + "% completion"
                + (average == null ? " · no scores yet" : " · average score " + average + "%");
    }

    public List<ClassroomStudent> students(String classroomId) throws SQLException {
        authorization.require(Permission.GRADE_ASSIGNMENTS);
        repository.assertTeacher(classroomId, session.userId());
        return repository.students(classroomId);
    }

    public void grade(String assignmentId, String studentId, Integer score, String feedback) throws SQLException {
        authorization.require(Permission.GRADE_ASSIGNMENTS);
        repository.saveFeedback(assignmentId, studentId, score, feedback, session.userId());
    }

    public void gradeBulk(String assignmentId, List<String> studentIds, Integer score, String feedback) throws SQLException {
        authorization.require(Permission.GRADE_ASSIGNMENTS);
        if (studentIds == null || studentIds.isEmpty()) throw new IllegalArgumentException("At least one student is required.");
        for (String studentId : studentIds) repository.saveFeedback(assignmentId, studentId, score, feedback, session.userId());
    }

    public Optional<AssignmentFeedback> feedback(String assignmentId) throws SQLException {
        authorization.require(Permission.PLAY_LESSONS);
        repository.assertStudentForAssignmentForService(assignmentId, session.userId());
        return repository.feedback(assignmentId, session.userId());
    }

    public List<FeedbackHistory> feedbackHistory(String assignmentId, String studentId) throws SQLException {
        authorization.require(Permission.GRADE_ASSIGNMENTS);
        return repository.feedbackHistory(assignmentId, studentId);
    }

    public List<GradebookRow> gradebook(String classroomId) throws SQLException {
        authorization.require(Permission.VIEW_ANALYTICS);
        repository.assertTeacher(classroomId, session.userId());
        return repository.gradebook(classroomId);
    }

    public List<ClassroomAnnouncement> announcements(String classroomId) throws SQLException {
        authorization.require(Permission.VIEW_LIBRARY);
        repository.assertMember(classroomId, session.userId());
        return repository.announcements(classroomId);
    }

    public ClassroomAnnouncement announce(String classroomId, String title, String body) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        return repository.createAnnouncement(classroomId, title, body, session.userId());
    }

    public List<ClassroomMember> teamMembers(String classroomId) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        repository.assertTeacher(classroomId, session.userId());
        return repository.teamMembers(classroomId);
    }

    public void addTeamMember(String classroomId, String username, ClassroomRole role) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        repository.addTeamMember(classroomId, username, role, session.userId());
    }

    public void removeTeamMember(String classroomId, String memberId) throws SQLException {
        authorization.require(Permission.AUTHOR_COURSES);
        repository.removeTeamMember(classroomId, memberId, session.userId());
    }
}
