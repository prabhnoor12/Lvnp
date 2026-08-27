# Learn VLC

## Java desktop application

The main implementation is now a Java 21 + JavaFX + Maven desktop application.

Run it with:

```bash
mvn javafx:run
```

In this workspace, use `mvn -s maven-settings.xml javafx:run` if Maven reports that its default cache is not writable.

To build a self-contained Windows application image with a bundled Java runtime:

```powershell
.\package.ps1
```

The output is `target/dist/LearnVLC`. VLC remains a separate prerequisite; see [VLC-REQUIREMENTS.md](VLC-REQUIREMENTS.md).

Run the environment check before building:

```powershell
.\check-env.ps1
```

The project includes Maven settings under `.mvn/`, so Maven uses the workspace-local cache and the JDK compatibility flags automatically. These flags keep Java 24’s native-access and `Unsafe` startup warnings out of normal builds.

Install VLC Media Player on the machine first. The app uses vlcj to discover the local VLC installation, embed its video surface, and play local course videos.

The current Java slice provides a window, course sidebar, local video picker, VLC playback, play/pause/stop controls, a seek bar, playback speed, and automatic progress saving.

## Stronger workflows

- Import a folder containing `course.json` to create validated courses, modules, lessons, transcripts, and quizzes. Video, WebVTT, and SRT paths are relative to the manifest folder.
- Use **Setup check** to diagnose Java, VLC, and writable storage issues.
- Use **Export library** to create a portable ZIP of learning data. **Restore backup** accepts both `.db` snapshots and exported ZIP archives.
- The **Analytics** action reports watched minutes, completed lessons, and quiz accuracy.
- Accounts isolate learning data per user, including progress, notes, bookmarks, quiz attempts, completions, and watch history.
- Teachers can manage classrooms, assignments, announcements, grade history, bulk grading, learner filters, and CSV gradebook export.
- Course authors can preview/import manifests, edit metadata, create modules and lessons, add quiz questions, and restore prior versions.
- Optional school synchronization is enabled with `LEARN_VLC_SYNC_ENDPOINT` and `LEARN_VLC_SYNC_TOKEN`; see [SYNC_API.md](SYNC_API.md).
- Course version snapshots currently cover metadata, lifecycle, folders, and tags; media/content rollback is not yet a full asset snapshot.

Example `course.json`:

```json
{
  "title": "Focus Fundamentals",
  "description": "A short offline course.",
  "modules": [{
    "title": "Module 1",
    "lessons": [{
      "title": "Getting started",
      "video": "videos/01-start.mp4",
      "transcript": "transcripts/01-start.vtt",
      "questions": [{
        "prompt": "What should you do first?",
        "options": ["Prepare", "Rush", "Skip"],
        "correctOption": 0
      }]
    }]
  }]
}
```

## Layering

- `com.learnvlc.player.PlaybackService` — the only layer that talks to vlcj.
- `com.learnvlc.data.Database` and `ProgressRepository` — SQLite connection, schema, and persistence.
- `com.learnvlc.model.LessonProgress` — learning data model.
- `com.learnvlc.LearnVlcApp` — JavaFX presentation and user interaction.

Progress is stored at `~/.learn-vlc/learning.db`, with up to ten automatic snapshots in `~/.learn-vlc/backups/`. The library currently models Course -> Module -> Lesson and seeds one starter course. The browser files in the repository are an earlier UI prototype and remain as a reference for the upcoming learning features.

## Legacy browser prototype

The browser files below are an earlier, dependency-free prototype used to validate the learning workflow. The supported product is the JavaFX desktop application described above; the browser prototype does not include the desktop authentication, classroom, authoring, or synchronization features.

## MVP features

- Open a local course video and play it at 0.75x–2x speed.
- Save playback progress in the browser.
- Add and jump to timecoded bookmarks.
- Add timecoded notes.
- Search and seek through a starter transcript.
- Complete a one-question knowledge check.

## Run it

Open `index.html` in a modern browser, then choose a local video. No server or install is required.

## Windows deployment

Install WiX Toolset and create an MSI:

```powershell
.\package.ps1 -InstallerType msi -VlcHome "C:\Program Files\VideoLAN\VLC"
```

The `-VlcHome` option is explicit because VLC redistribution rights must be confirmed by the deploying organization. Without it, install VLC separately through the school’s software-management system.

For a testable folder build:

```powershell
.\package.ps1 -InstallerType app-image
```

`Install-LearnVLC.ps1` supports silent school deployment. `Update-LearnVLC.ps1` downloads and SHA-256-verifies release MSI packages from an HTTPS manifest.
