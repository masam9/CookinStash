# Task: New app icon (fried egg) + v0.3.1

> Instructions for Claude (Claude Code). The new icon comes with this task in `cookinstash-icon.zip`,
> whose folder paths match the repo root. Work through the steps in order. If a step fails, stop and
> report instead of working around it.

## What changes

The launcher icon becomes a **flat fried egg on basil green**: a cream egg white with a subtle golden
crispy edge at the bottom right, and a honey yolk with a soft highlight. Preview:
`tools/icon/preview.png`.

It stays an **adaptive icon made of Android VectorDrawables** (no PNGs, no SVGs; minSdk is 26):

| File in the zip | Status |
|---|---|
| `android/app/src/main/res/drawable/ic_launcher_foreground.xml` | replaced (the egg) |
| `android/app/src/main/res/drawable/ic_launcher_background.xml` | **new** (flat basil green `#1E5E46`) |
| `android/app/src/main/res/drawable/ic_launcher_monochrome.xml` | **new** (themed icons on Android 13+) |
| `android/app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` | replaced (uses the three drawables above) |
| `tools/icon/gen_icon.py` | **new** (script that generates the icon files + preview) |
| `tools/icon/preview.png` | **new** |

**Do not change the artwork** (paths, colours, sizes, centring). The egg is measured to sit exactly
in the centre and inside the 66 dp safe zone. If anything really has to change, change it in
`tools/icon/gen_icon.py`, regenerate with `python3 tools/icon/gen_icon.py <outdir>`, and copy the
three `ic_launcher_*.xml` files over. Don't hand-edit the XML.

## Steps

### 1. Branch
Create `feature/new-app-icon` from an up-to-date `main` (currently v0.3.0, `versionCode = 3`).

### 2. Put the icon in, and make sure it really shows up
1. Unzip `cookinstash-icon.zip` over the repo root, so the files land on the paths above.
2. Delete `<color name="ic_launcher_background">` from `android/app/src/main/res/values/colors.xml`.
   The background is a drawable now. If `colors.xml` is then empty, delete the file.
3. Checks:
   - `AndroidManifest.xml` still has `android:icon="@mipmap/ic_launcher"` and
     `android:roundIcon="@mipmap/ic_launcher"`.
   - `grep -rn "ic_launcher_background" android/app/src` finds only the new drawable and its
     reference in `mipmap-anydpi-v26/ic_launcher.xml`, not the old colour.
   - There are no PNG launcher icons (`mipmap-*dpi/ic_launcher*.png`). If you find any, delete them,
     because they would override the adaptive icon on some launchers.
   - Leave the notification icon (`drawable/ic_stat_recipe.xml`) alone. It's a separate small
     white icon and isn't part of this change.

### 3. Version 0.3.1
In `android/app/build.gradle.kts`, set `versionCode = 4` and `versionName = "0.3.1"`.

### 4. Release notes, written for users
Add this section at the top of `CHANGELOG.md`, above `## [0.3.0]`. It becomes the text of the GitHub
release, so it's written for **people who use the app, not developers**: plain words, no file names,
no technical terms.

```
## [0.3.1] - <today's date, YYYY-MM-DD>

### New
- **A fresh new look.** CookinStash has a new app icon: a sunny fried egg on a green background.
  You'll spot it faster on your home screen.
- **Matches your phone's style.** If you use themed icons (Android 13 and newer), the icon now
  changes colour to match your wallpaper, like your other apps.

Just install the update over your current version. Your saved recipes and settings stay.
```

Keep this wording. Fix only real mistakes, like the date.

### 5. Build and check
From `android/`, run `./gradlew testDebugUnitTest assembleRelease`. It must pass.

### 6. Commit (this message is for developers)
One commit. The message carries the technical details, since the release notes don't:

```
New launcher icon (fried egg) and v0.3.1

- Replace the adaptive launcher icon with a flat fried egg on basil green (#1E5E46),
  all VectorDrawables:
  - drawable/ic_launcher_foreground.xml: egg, crisp edge, yolk
  - drawable/ic_launcher_background.xml: new, flat colour (replaces @color/ic_launcher_background)
  - drawable/ic_launcher_monochrome.xml: new, themed-icon layer (Android 13+)
  - mipmap-anydpi-v26/ic_launcher.xml: point to the drawables, add <monochrome>
- Remove the unused ic_launcher_background colour from values/colors.xml
- Add tools/icon/gen_icon.py (generates the icon XML + preview) and tools/icon/preview.png
- Artwork is centred on the 108x108 canvas and stays inside the 66 dp safe zone
- Bump versionCode 3 -> 4, versionName 0.3.0 -> 0.3.1
- CHANGELOG: user-facing 0.3.1 notes
```

Add the usual attribution lines at the end.

### 7. Pull request, ready to merge
1. Push the branch and open a PR into `main`:
   - **Title:** `New app icon + v0.3.1`
   - **Description:** a short summary, the preview image (`tools/icon/preview.png`), the file table
     above, and this checklist for Sabri:
     - [ ] Installed the APK from this PR's CI run; the new icon shows on the home screen and in
           the app drawer
     - [ ] Looks right in the launcher's icon shape (circle, squircle, etc.)
     - [ ] Looks right with themed icons on (Android 13+: long-press the home screen → Wallpaper & style)
     - [ ] Updating over v0.3.0 keeps the saved recipes and the Gemini key
2. Wait until the **Android build** check on the PR is green. If it fails, fix it and push again.
3. "Ready to merge" means: CI green, no conflicts with `main`, not a draft, and the description is
   complete. **Don't merge it yourself.** Tell Sabri it's ready, with the PR link and where to
   download the test APK (the CI run's artifacts).

### 8. Release v0.3.1, after Sabri has merged the PR
Only once the PR is merged into `main`:
1. Start the release build on `main`:
   `gh workflow run android.yml --ref main -f publish=true`
   (or Actions → Android build → Run workflow on `main`, with **Publish a release** ticked).
2. Watch it (`gh run watch`), then check `gh release view v0.3.1`. The release must have
   `cookinstash-v0.3.1.apk` attached and the 0.3.1 section from step 4 as its notes.
3. If the run stops with "RELEASE_KEYSTORE_BASE64 secret is missing", don't work around it. Tell
   Sabri the signing secrets need to be set up first (SETUP.md, "Publishing a release").

### 9. Report back
Send Sabri: the PR link (step 7), then the release link once it's published (step 8), each with a
one-line summary.
