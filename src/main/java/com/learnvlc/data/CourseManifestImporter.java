package com.learnvlc.data;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.learnvlc.model.CourseManifest;
import com.learnvlc.model.CourseImportPreview;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/** Validates and imports a course.json manifest and its local assets. */
public final class CourseManifestImporter {
    private final ObjectMapper mapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true);
    private final CourseLibraryRepository library;
    private final TranscriptRepository transcripts;
    private final QuizRepository quizzes;

    public CourseManifestImporter(CourseLibraryRepository library, TranscriptRepository transcripts, QuizRepository quizzes) {
        this.library = library; this.transcripts = transcripts; this.quizzes = quizzes;
    }

    public String importManifest(Path manifestFile) throws Exception {
        CourseManifest manifest = mapper.readValue(manifestFile.toFile(), CourseManifest.class);
        validate(manifest, manifestFile.getParent());
        String courseId = library.createCourse(manifest.title(), manifest.description());
        int moduleOrder = 1;
        for (var module : manifest.modules()) {
            String moduleId = library.createModule(courseId, module.title(), moduleOrder++);
            int lessonOrder = 1;
            for (var lesson : module.lessons()) {
                Path video = manifestFile.getParent().resolve(lesson.video()).normalize();
                String lessonId = library.createLesson(moduleId, lesson.title(), video.toAbsolutePath().toString(), lessonOrder++);
                if (lesson.transcript() != null && !lesson.transcript().isBlank()) {
                    Path transcript = manifestFile.getParent().resolve(lesson.transcript()).normalize();
                    var cues = transcript.toString().toLowerCase().endsWith(".srt")
                            ? SubRipParser.parse(transcript) : WebVttParser.parse(transcript);
                    transcripts.replace(lessonId, cues);
                }
                if (lesson.questions() != null) for (var question : lesson.questions()) {
                    quizzes.addQuestion(lessonId, question.timeMs(), question.prompt(), question.options(), question.correctOption());
                }
            }
        }
        return courseId;
    }

    public CourseImportPreview preview(Path manifestFile) throws Exception {
        CourseManifest manifest = mapper.readValue(manifestFile.toFile(), CourseManifest.class);
        validate(manifest, manifestFile.getParent());
        int lessons = 0, transcripts = 0, questions = 0;
        for (var module : manifest.modules()) for (var lesson : module.lessons()) {
            lessons++;
            if (lesson.transcript() != null && !lesson.transcript().isBlank()) transcripts++;
            if (lesson.questions() != null) questions += lesson.questions().size();
        }
        return new CourseImportPreview(manifest.title(), manifest.modules().size(), lessons, transcripts, questions);
    }

    private static void validate(CourseManifest manifest, Path base) throws IOException {
        if (manifest == null || manifest.title() == null || manifest.title().isBlank()) throw new IOException("Manifest title is required");
        if (manifest.modules() == null || manifest.modules().isEmpty()) throw new IOException("Manifest must contain at least one module");
        for (var module : manifest.modules()) {
            if (module == null || module.title() == null || module.title().isBlank()) throw new IOException("Every module needs a title");
            if (module.lessons() == null || module.lessons().isEmpty()) throw new IOException("Every module needs at least one lesson");
            for (var lesson : module.lessons()) {
                if (lesson == null || lesson.title() == null || lesson.title().isBlank() || lesson.video() == null || lesson.video().isBlank()) {
                    throw new IOException("Every lesson needs a title and video path");
                }
                Path video = base.resolve(lesson.video()).normalize();
                if (!Files.isRegularFile(video)) throw new IOException("Missing lesson video: " + lesson.video());
                if (lesson.transcript() != null && !lesson.transcript().isBlank()
                        && !Files.isRegularFile(base.resolve(lesson.transcript()).normalize())) {
                    throw new IOException("Missing transcript: " + lesson.transcript());
                }
                if (lesson.questions() != null) for (var question : lesson.questions()) {
                    if (question == null || question.prompt() == null || question.options() == null || question.options().size() != 3
                            || question.correctOption() < 0 || question.correctOption() >= question.options().size()) {
                        throw new IOException("Each quiz question needs three options and a valid correctOption");
                    }
                }
            }
        }
    }
}
