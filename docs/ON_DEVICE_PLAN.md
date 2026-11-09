# Plan: Move recipe extraction onto the phone (v0.3.0)

> Execution plan for Claude (Claude Code). Work through the phases in order, one commit per phase,
> all on one branch (`claude/on-device-extraction`) and one PR. After each phase the app must
> build and the unit tests must pass (`./gradlew testDebugUnitTest assembleRelease` in `android/`).

## Goal

Today the app sends every link to the Python server in `backend/` (yt-dlp + Gemini). After this
update the phone does that work itself, so **no PC and no hosted server are needed**:

```
 Phone (Android app)                                              Google Gemini
 ───────────────────                                              ─────────────
 Share link → yt-dlp on the phone reads the caption
           → ask Gemini for the recipe (REST, user's own key) ──▶ structured JSON
           → caption had no recipe?
               YouTube: send the video URL ─────────────────────▶ watches video
               TikTok/Instagram: yt-dlp downloads a small mp4,
               send it, delete it afterwards ───────────────────▶ watches video
 → save in Room (unchanged)
```

**The server is removed from the repo.** No "own server" mode, no server URL / app token in
Settings, no `backend/` folder. It stays in the git history (tag `v0.2.0`), so it can come back
later as a feature if there is ever a real server.

## Decisions

| # | Decision | Why | Consequence |
|---|---|---|---|
| 1 | **Small videos are sent to Gemini inline** (≤ 15 MB, base64 in the request). Only bigger ones use the Files API (upload → wait until processed → delete). | Inline is one request with no upload-and-poll wait. Most 480p Reels/TikToks are a few MB. | Two code paths for video. The Files API path is only hit for long or high-res videos. |
| 2 | **No ffmpeg in the app.** yt-dlp only downloads single files that already contain video *and* audio (no merging). | Saves ~15 MB of APK. Short-form platforms almost always offer such a file. | If a post only has separate video/audio streams, the download fails and the app falls back to the normal error with **Paste text** / **Type it myself**. YouTube isn't affected (Gemini watches it by URL). |
| 3 | **The recipe server is removed** from the repo instead of kept as an optional mode. | Personal-use app, no server exists. Less code and settings to maintain. | Everything runs on the phone. The server can be restored from git history (`v0.2.0`) if needed later. |

## Ground rules for the executor

- **Don't guess library APIs.** Before writing code against youtubedl-android or the Gemini REST
  API, read their current docs / README / sample app and use the version you actually depend on.
- **Behaviour must match the backend.** `backend/app/llm.py`, `fetch.py`, `main.py` and
  `schemas.py` are the reference: same system prompt, same schema, same "good enough" rule,
  same error codes. Port them, don't redesign them. Only delete `backend/` in Phase 7, after the
  port is done.
- **No API key in the APK.** The key keeps coming only from `Settings.geminiApiKey`
  (encrypted with `SecretStore`). Never log it.
- **Keep the UI flow.** `AddRecipeScreen`, the paste-text fallback and "Type it myself" keep
  working exactly as now. Only the thing behind `RecipeRepository` changes.
- Keep the existing code style: manual DI in `RecipeApp`, kotlinx.serialization, OkHttp,
  coroutines. No Hilt, no new architecture.

## Known trade-offs (accepted)

| Trade-off | Mitigation in this plan |
|---|---|
| APK grows from ~7.4 MB to roughly 20–25 MB (Python + yt-dlp) | arm64-v8a only for release, no ffmpeg |
| Python start-up adds a few seconds | Warm up yt-dlp in the background at app start |
| Video upload uses mobile data | 480p preferred, 80 MB cap, file deleted right after |
| Some videos can't be downloaded without ffmpeg (Decision 2) | Falls back to Paste text / Type it myself |
| Code fixes need a new APK | yt-dlp updates itself inside the app (Phase 4) |
| Android may kill a long extraction if the user leaves the app | WorkManager + notification (Phase 5) |

---

## Phase 1: Add yt-dlp to the app

1. Add youtubedl-android from **Maven Central** (the `io.github.junkfood02.youtubedl-android`
   artifacts, which Seal uses), so `settings.gradle.kts` needs no JitPack. Add only the
   `library` artifact. **Do not add the `ffmpeg` or `aria2c` artifacts.** Pin the latest stable
   version.
2. Apply the packaging settings the library README requires (at the time of writing:
   `android:extractNativeLibs="true"` in the manifest and
   `packaging { jniLibs { useLegacyPackaging = true } }`). Check the README.
3. ABIs: release builds `arm64-v8a` only (`ndk { abiFilters += "arm64-v8a" }`). Debug builds
   also add `x86_64` so the emulator works.
4. New `data/local/YtDlp.kt`: a small wrapper object that
   - calls `YoutubeDL.getInstance().init(context)` once, on `Dispatchers.IO`, behind a `Mutex`.
     Lazy, and also triggered from `RecipeApp.onCreate` in a background coroutine (warm-up);
   - exposes `suspend fun info(url): SourceContent` (equivalent of `fetch_source`: no download,
     `--no-playlist`, socket timeout 20 s, first entry if it's a playlist);
   - exposes `suspend fun downloadVideo(url, dir): File`. Format string **without merging**,
     because there's no ffmpeg:
     `best[height<=480][ext=mp4]/best[height<=720][ext=mp4]/best[ext=mp4]/best`,
     `--max-filesize 80M`, output into a fresh folder under `context.cacheDir`;
   - maps yt-dlp failures to `ExtractException("fetch_failed", <readable message>)`.
5. Licence check: youtubedl-android is GPL-3.0 and the app is GPL-3.0, so that's fine. Add it
   to the README credits.

**Done when:** the release build passes and the CI log shows the APK size (see Phase 7, step 2).

## Phase 2: Gemini REST client (port of `llm.py`)

New `data/remote/GeminiClient.kt` (OkHttp + kotlinx.serialization, same style as `GeminiModels.kt`):

1. `generateContent` on `https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`
   with header `x-goog-api-key`. Model = `Settings.geminiModel`, or `Settings.DEFAULT_MODEL`
   if that's blank.
2. Copy `SYSTEM` from `llm.py` **word for word** into `systemInstruction`.
3. Structured output: `responseMimeType = "application/json"` plus a response schema equivalent
   to `ExtractedRecipe` in `schemas.py` (including the field descriptions). Use whichever schema
   field the current Gemini REST docs recommend. Parse the response into a new
   `ExtractedRecipe` data class (`isRecipe` + the `RecipeDto` fields).
4. Three entry points, as in `llm.py`:
   - `extractFromText(src)`: context text only (port `_context_text`).
   - `extractFromYoutube(src)`: `fileData { fileUri = src.url }` plus the context text.
   - `extractFromVideoFile(src, file)`:
     - if the file is **≤ 15 MB**, send it inline (`inlineData`, base64, `video/mp4`). That's
       faster, with no polling;
     - otherwise use the Files API resumable upload, poll `files/{name}` until `ACTIVE`
       (timeout 120 s, every 2 s), generate, and **always delete** the remote file in `finally`.
5. Error mapping, same as `_generate`:
   - 429 → `busy`
   - 400/401/403 with a key problem → `bad_api_key`
   - 404 → `bad_model`
   - 5xx → `llm_error`
   - empty or blocked response → `llm_error`
   - no key set → `no_api_key` with the message "Add your Gemini API key in Settings".
   Reuse `ExtractException`.
6. OkHttp read timeout 120 s, write timeout 120 s (uploads).

## Phase 3: Local extractor replaces the server calls (port of `main.py`)

1. New class `LocalExtractor` with `suspend fun extract(sharedText): RecipeDto` and
   `suspend fun extractText(text): RecipeDto`. It takes `YtDlp` and `GeminiClient` as
   constructor parameters (wired in `RecipeApp`), so tests can pass fakes.
2. The flow, from `main.py:extract`:
   1. `UrlParser.findUrl`, then clean tracking params (port `TRACKING_PARAMS` / `clean_url`
      into `UrlParser` if it isn't there yet, and add tests).
   2. `YtDlp.info(url)`.
   3. `extractFromText`. If it isn't good enough (`isRecipe && ingredients.size >= 2 && confidence != "low"`):
      YouTube → `extractFromYoutube`; others → `downloadVideo` + `extractFromVideoFile`, then
      delete the temp folder in `finally`.
   4. Same 422-style outcomes as the backend: `no_recipe_in_text` / `no_recipe` with the same
      user messages (they mention "paste the recipe text instead").
   5. Return a `RecipeDto` with `SourceDto(platform, url, author, thumbnail)`, so `save()` in
      `RecipeRepository` stays untouched.
   6. `extractText` = `extractFromText` on a `SourceContent(platform="other", description=text)`.
4. **Timing logs:** log each step's duration with `Log.i("Extract", …)` (yt-dlp info, caption
   pass, download, upload/inline, video pass, total). Never log the key or the caption text.
5. **Speed-up:** for TikTok/Instagram, start `downloadVideo` in a parallel `async` while the
   caption pass runs. If the caption is good enough, cancel it and delete the file. Skip this for
   YouTube.
6. `RecipeRepository.importFromLink` / `importFromText` call `LocalExtractor` instead of `api()`.
   `save()` stays the same.
7. **Remove the server code from the app:**
   - Delete the Retrofit `ExtractService`, `ExtractApi.create()` and the `retrofit` +
     `converter-kotlinx-serialization` dependencies. Keep the DTOs (`RecipeDto`, `SourceDto`,
     `IngredientDto`) and `ExtractException`, and move them into a `data/model` file.
     `GeminiModels.kt` uses `ExtractApi.json`, so move that `Json` instance too.
   - `Settings`: remove `serverUrl`, `appToken`, `DEFAULT_URL`, `normalizeUrl`, and delete the
     old `server_url` / `app_token` prefs once at startup. Update the doc comments, which
     currently say "Blank = the server uses its .env key".
   - `SettingsScreen`: remove the server address and app token fields. If no Gemini key is
     set, show a hint ("Add your Gemini API key to extract recipes").
   - Error texts that mention "the recipe server" or "server address in Settings" (e.g. the
     `network` error) now say "Check your internet connection".
   - `network_security_config.xml`: drop `cleartextTrafficPermitted="true"`, since everything
     is HTTPS now. Remove the file and the manifest attribute if nothing else needs them.

## Phase 4: Keeping yt-dlp up to date

1. `YtDlp.update()` calls the library's update function (STABLE channel). It shares the same
   `Mutex` as extractions, so **an update never runs during an extraction**. Seal had a "bad
   local file header" bug from exactly that.
2. At app start, update in the background **at most once per 24 h**. Store the last-check time
   in prefs, and do it only on unmetered networks.
3. On a `fetch_failed` from yt-dlp: update once, then retry the fetch once. Never loop.
4. Settings: show "yt-dlp version: …", plus an "Update now" button with a result snackbar.

## Phase 5: Keep running when the user leaves the app

1. Add WorkManager. Move the import into an `ExtractWorker` (CoroutineWorker) with
   `setExpedited` / `setForeground` and an ongoing notification: "Getting recipe…". When it's
   done, show "Recipe ready: <title>", and tapping it opens the recipe. On failure, show the
   error, and tapping it opens AddRecipeScreen with the link prefilled.
2. Manifest: `POST_NOTIFICATIONS` (ask at first share on Android 13+), plus `FOREGROUND_SERVICE`
   and `FOREGROUND_SERVICE_DATA_SYNC`, with the worker's foreground service type `dataSync`.
3. `AddViewModel` enqueues the work (unique work keyed by the cleaned URL, so a double share
   doesn't run twice) and observes its state, so the current loading UI keeps working when the
   app stays open.
4. The paste-text path can stay in the ViewModel. It's quick.

## Phase 6: Tests

JVM unit tests (add `com.squareup.okhttp3:mockwebserver` as a test dependency):
- `UrlParser`: tracking params removed, share texts from each app (extend `DomainTest`).
- `GeminiClient` against MockWebServer: request has the key header, system prompt and schema;
  parses a sample JSON response; each error code maps correctly (429, 403, 404, 500, empty
  candidates).
- `LocalExtractor` with a fake yt-dlp + fake Gemini:
  - good caption → no video pass;
  - bad caption + YouTube → `fileUri` pass;
  - bad caption + TikTok → download + video pass, and the temp file is deleted;
  - download fails + no recipe → `no_recipe_in_text`;
  - yt-dlp fails → one update + one retry.

## Phase 7: Docs, version, CI

1. `versionCode = 3`, `versionName = "0.3.0"`.
2. CI (`.github/workflows/android.yml`): after "Name the APK", write the APK size to
   `$GITHUB_STEP_SUMMARY`.
3. `CHANGELOG.md`: a `## [0.3.0]` section covering: no server or PC needed any more (the
   server setting is gone), the yt-dlp auto-update, background extraction with notifications,
   the bigger APK, arm64 only, and that some videos may need Paste text (Decision 2).
4. **Delete `backend/`** (the whole folder, including its Dockerfile and `.env.example`). Remove
   any `.gitignore` entries that only existed for it.
5. `README.md`: new "How it works" (the diagram above, with no server column). Getting started
   is just "install the APK and add your Gemini key". Update Limitations (mobile data use,
   arm64 only, Decision 2) and remove the line "The server currently runs on your own
   computer". In the Roadmap, replace "Hosted server, so no computer is needed" with "Optional
   own server (restore from `v0.2.0`)". Add a short "Decisions" section that links to this file.
6. `SETUP.md`: remove everything about the server (Python, uvicorn, `adb reverse`, server
   address). Keep: getting a Gemini key, building and installing the app, publishing a release.
7. `docs/PLAN.md`: add a note at the top that the backend part was replaced by on-device
   extraction in v0.3.0 (see this file).

## Manual test checklist (Sabri, on a real phone)

Claude can't run these. Put them in the PR description as a checklist:

- [ ] Fresh install, add Gemini key, then share a link
- [ ] YouTube Short with the recipe in the description → recipe in ~10 s
- [ ] YouTube video with the recipe only spoken → video pass works
- [ ] TikTok with the recipe in the caption
- [ ] TikTok / Instagram Reel with "recipe in video 👀" → download + video pass
- [ ] Share, then switch back to TikTok immediately → notification "Recipe ready" arrives
- [ ] Airplane mode → clear error + paste-text option
- [ ] Wrong API key → "key rejected" message
- [ ] Update over v0.2.0 keeps saved recipes and the Gemini key; old server settings are gone
- [ ] A post that only has separate video/audio streams → clear error + Paste text (Decision 2)
- [ ] Settings → "Update now" shows a yt-dlp version
- [ ] Check logcat `Extract` timings and note them in the PR
- [ ] Note the installed size in Android Settings → Apps
