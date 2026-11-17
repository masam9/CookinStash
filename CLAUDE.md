# CookinStash

My Android app (Kotlin, Jetpack Compose, Room). It turns cooking videos from TikTok, Instagram and
YouTube into saved recipes. Everything runs on the phone: yt-dlp (youtubedl-android) reads the post,
and Gemini extracts the recipe with the user's own API key. There is no server.

## Layout

- `android/`: the app. Code is in `android/app/src/main/java/com/sabri/recipes` (`data`, `domain`, `ui`, `work`).
- `ui/theme/`: colors, type, shapes and motion (`Motion.kt`).
- `docs/`: setup, plans, design references. `docs/design/MOTION.md` is the motion guide.
- `CHANGELOG.md` (repo root): one section per version; the release uses it as the notes.
- `tools/icon/gen_icon.py`: generates the launcher icon. Change it there, never hand-edit `ic_launcher_*.xml`.
- `.github/workflows/android.yml`: CI build and the release.

## Design rules for every change

- **Motion:** every new screen, dialog, list or control follows `docs/design/MOTION.md`, without me
  asking. Simple motion for moving between screens. Creative motion for what happens inside a
  screen: controls, lists changing, layout changes and the color/mode circle. Smooth for checking off
  ingredients and errors. Use the tokens
  in `ui/theme/Motion.kt`, go through the checklist at the end of that file, and say in the PR which
  patterns you used.
- **Colors:** only `MaterialTheme.colorScheme` roles, never hex values in screens. Everything must
  work in all nine colors and in light and dark. Text at least 4.5:1.
- **Type and shapes:** only the styles in `ui/theme/Theme.kt`.
- **Accessibility:** touch targets at least 48 dp, a `contentDescription` on icon-only buttons,
  nothing shown by color alone, works with the largest font size.

## Before every PR

From `android/`, run `./gradlew testDebugUnitTest assembleRelease`. It must pass.

## How I work

- One task, one branch from a fresh `main` (`fix/…`, `feature/…`, `docs/…`, `chore/…`), one PR. Put `Closes #N` in the PR when it closes an issue.
- **I merge PRs myself.** Get the PR ready (CI green, no conflicts, not a draft), then stop and tell me.
- **Release only when I say so:** `gh workflow run android.yml --ref main -f publish=true`. If signing secrets are missing, stop and tell me. Don't work around it.
- If the code doesn't match what a task describes, stop and tell me instead of guessing.

## Writing

- **Write as me.** Issues, PR descriptions, commit messages and code comments are in the first person, as if I wrote them.
- **No AI attribution anywhere.** No `Co-Authored-By`, no "Generated with/by Claude Code" footer, no session links, no robot emoji. Not in commits, PRs, issues or comments.
- Plain words and short sentences. Commit messages carry the technical detail.
- `CHANGELOG.md` is for people who use the app: plain words, no file names. Sections `### Added`, `### Changed`, `### Fixed`, one line per change, and the "Full Changelog" compare link at the end.

## Versions

Semantic Versioning. Patch (+0.0.1): something broken works again. Minor (+0.1.0): new behavior people notice.
A release PR bumps `versionName` and raises `versionCode` by 1 in `android/app/build.gradle.kts`, and adds the changelog section.

## Never

- Change the app ID or package `com.sabri.recipes`, the names of stored settings, or the database file `recipes.db`.
- Change the Room schema without a migration.
- Log, export or back up the Gemini API key. It is only sent in the `x-goog-api-key` header.
- Guess Gemini model IDs or library APIs. Check the current docs first.
- Add a server, analytics or accounts.
