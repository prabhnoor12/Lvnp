# Classroom features

The first classroom module supports the minimum teacher/student workflow:

1. An authenticated Teacher or Admin chooses the Classroom screen.
2. The teacher selects a course and creates a class.
3. Learn VLC generates a six-character join code.
4. Students enter that code to enroll.
5. The teacher selects the class and creates a required course assignment.
6. Students see their enrolled classes and assignments.
7. Students mark assignments complete.
8. Teachers select a student and assignment to save a score and written feedback.
9. Teachers can apply a score and feedback to multiple selected students with bulk grading.
10. Students see feedback and scores on their assignments.
11. Students and teachers can review feedback history; teachers can open Gradebook to review completion, missing required work, average score, and per-assignment status.
12. Teachers can filter learners, export the gradebook as CSV, and post announcements that appear to enrolled students.
13. Owners add Teachers, Assistants, and Observers to the teaching team.

Classroom membership, scoped team roles, assignment progress, feedback, gradebook summaries, and announcements are stored separately from the course library so richer class analytics can evolve without changing course content.

Owners can manage the teaching team. Teachers and Assistants can create assignments, post announcements, and grade. Observers can view classroom content but cannot edit it. There is no class-delete operation exposed to Assistants.

The join-code flow and classroom records are currently local to the desktop database. Learning records are user-scoped locally; multi-device classroom synchronization still requires the authenticated school API described in [SYNC_API.md](SYNC_API.md).
