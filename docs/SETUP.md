# Developer setup

This guide takes you from a fresh computer to the app running on your phone, built from source.
It assumes **no prior Android experience**. Just want to use the app? Install the APK from the
[Releases page](https://github.com/masam9/CookinStash/releases) instead (see the
[README](../README.md#getting-started)).

Plan for about **30–45 minutes** the first time (mostly downloads).

---

## 0. What you're setting up

| Part | Folder | Language | Runs on | Job |
|---|---|---|---|---|
| **Android app** | `android/` | Kotlin | your phone | Reads the post (yt-dlp on the phone), asks Gemini for the recipe, recipe library |

Everything runs on the phone. Your computer is only needed to build the app. Since v0.3.0 there is
no recipe server any more (the old Python server is in the git history at tag `v0.2.0`).

---

## 1. Prerequisites

### What you need

| Thing | Why | Check if you already have it |
|---|---|---|
| A computer with **Linux, macOS or Windows** | Builds the app | n/a |
| ~**10 GB free disk space** | Android SDK + Gradle caches | n/a |
| **Git** | Downloads the code | `git --version` |
| **Java JDK 17 or 21** | Builds the Android app | `java -version` |
| **Android SDK** | Builds the Android app | Comes with Android Studio |
| A **64-bit Android phone** (Android 8.0+, arm64) and a **USB cable**, *or* an x86_64 emulator | To run the app | n/a |
| A **Google account** | For the free Gemini API key | n/a |

> **Terminal** = the text window where you type commands. On macOS: *Terminal* app. On Windows:
> *PowerShell*. On Linux: your terminal emulator. Commands in this guide go there, one line at a time.

### Install them

<details>
<summary><b>🐧 Linux</b></summary>

Ubuntu / Debian:
```bash
sudo apt update && sudo apt install -y git openjdk-21-jdk
```
Fedora: `sudo dnf install git java-21-openjdk-devel` · Arch: `sudo pacman -S git jdk21-openjdk`
</details>

<details>
<summary><b>🍎 macOS</b></summary>

Install [Homebrew](https://brew.sh) first (copy the one-line command from its homepage), then:
```bash
brew install git openjdk@21
```
</details>

<details>
<summary><b>🪟 Windows</b></summary>

Open PowerShell and run:
```powershell
winget install Git.Git Microsoft.OpenJDK.21
```
Close and reopen PowerShell afterwards so the new programs are found.
</details>

### Android Studio (recommended for beginners)

Android Studio installs the **Android SDK** for you and has a "Run" button.

1. Download it from **https://developer.android.com/studio** and install with the default options.
2. On first start, let the setup wizard download the SDK (choose **Standard**).
3. That's it. You don't need to create a project; you'll open this one.

<details>
<summary>Prefer the command line? (no Android Studio)</summary>

Download the *command line tools only* zip from the same page, then:
```bash
mkdir -p ~/Android/Sdk/cmdline-tools && cd ~/Android/Sdk/cmdline-tools
unzip ~/Downloads/commandlinetools-*.zip && mv cmdline-tools latest
export ANDROID_HOME=~/Android/Sdk          # add this line to ~/.bashrc or ~/.zshrc too
yes | $ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager --licenses
$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager "platforms;android-35" "build-tools;35.0.0" "platform-tools"
```
If you use [mise](https://mise.jdx.dev), `android/mise.toml` pins the JDK and Gradle: run `mise install` in `android/`.
</details>

---

## 2. Get the code

```bash
git clone https://github.com/masam9/CookinStash.git
cd CookinStash
```
Already have a copy from when the repository was called `recipe-saver`? It keeps working (GitHub
redirects the old address), but you can point it to the new name:
```bash
git remote set-url origin https://github.com/masam9/CookinStash.git
```
(Use the green **Code** button on the GitHub page to copy the exact URL. The repository is private,
so you need to be added as a collaborator and logged in, e.g. with `gh auth login`.)

---

## 3. Get a free Gemini API key

1. Go to **https://aistudio.google.com/apikey** and sign in with your Google account.
2. Click **Create API key** and copy it with the copy button.
3. Treat it like a password: **never commit it, never paste it in chats or issues.**

> The free tier is enough for testing. Google may use free-tier inputs to improve its models;
> the app only sends public post content.

The key never goes into the code or the APK: you paste it into the app's Settings (step 4c).

---

## 4. Build the app and put it on your phone

### 4a. Prepare the phone (one time)

1. **Settings → About phone → Software information** → tap **Build number** 7 times. This unlocks *Developer options*.
   (Wording varies a bit by brand; search "build number" in Settings.)
2. **Settings → Developer options** → turn on **USB debugging**.
3. Connect the phone with USB. A popup **"Allow USB debugging?"** appears: tick **Always allow** and tap **Allow**.

### 4b. Build and install

**With Android Studio:** *File → Open* → choose the **`android`** folder (not the repo root). Wait for
"Gradle sync" to finish (bottom bar, a few minutes the first time). Pick your phone in the device
dropdown at the top and press the green **▶ Run** button.

**From the terminal:**
```bash
cd android
./gradlew installDebug          # Windows: .\gradlew.bat installDebug
```
The first build downloads Gradle and libraries and takes a few minutes. Debug builds include
arm64 and x86_64 (for the emulator); release builds are arm64 only.

> Gradle needs to know where the Android SDK is. Android Studio handles this. On the command line, either set
> `ANDROID_HOME`, or create `android/local.properties` with `sdk.dir=/path/to/Android/Sdk`.

### 4c. Gemini key and model in the app

In **Settings** (icon at the top right of the home screen) **→ Gemini AI**:

1. Paste your key into **Gemini API key** (tap **Show** to check it).
2. Pick a **Gemini model**, or tap **Load all models for my key** to list every Gemini model your key can
   use, straight from Google. You can also type any model id.
3. Tap **Save**. The key and model stay saved on the phone, so you only do this once.
   The key is encrypted with the Android Keystore and left out of phone backups, so after
   moving to a new phone you paste it once more.

### 4d. Try it

Open a recipe video on YouTube → **Share → CookinStash**. The recipe should open within a few seconds.
The first share after installing can take a few seconds longer while yt-dlp is unpacked.

On Android 13+ the app asks once for permission to show notifications. Allow it to get a
"Recipe ready" notification when you go back to TikTok/Instagram right after sharing.

**See what takes how long:** with the phone connected, `adb logcat -s Extract` shows the time of each
step (yt-dlp, caption pass, download, video pass, total).

---

## 5. Run the tests

```bash
cd android && ./gradlew testDebugUnitTest
```
Unit tests cover amount scaling, fraction and link parsing, the Gemini client (against a local fake
server) and the extraction flow (with a fake yt-dlp and a fake Gemini).
Results: `android/app/build/reports/tests/testDebugUnitTest/index.html`.

---

## 6. Project layout

```
android/app/src/main/java/com/sabri/recipes/
  MainActivity.kt            receives shared links (share sheet) and notification taps
  RecipeApp.kt               manual dependency container, yt-dlp warm-up and daily update
  data/LocalExtractor.kt     link → recipe: caption pass, then video pass if needed
  data/local/YtDlp.kt        yt-dlp on the phone: read the post, download the video, update
  data/remote/GeminiClient.kt   Gemini REST: text, YouTube URL, video (inline or Files API)
  data/remote/GeminiPrompt.kt   system prompt + JSON schema for the answer
  data/model/                shared data classes and ExtractException (error codes)
  data/db/                   Room database: recipes, ingredients, categories
  data/RecipeRepository.kt   one place the screens get/save data
  work/                      background import (WorkManager) and its notifications
  domain/                    pure logic: scaling, fraction formatting/parsing, URL parsing (unit-tested)
  ui/                        Compose screens: home, add, recipe, edit, categories, settings
```

---

## 7. Troubleshooting

| Problem | Fix |
|---|---|
| *"Add your Gemini API key in Settings"* | Settings → Gemini API key → paste it → **Save**. |
| *"The Gemini API key was rejected"* | Copy the key again from aistudio.google.com/apikey using the copy button. |
| *"Gemini model … wasn't found"* | The model id is wrong or not available for your key. Tap **Load all models for my key** in Settings and pick one. |
| *"AI service error (503)"* | The model is overloaded (common for the newest models on the free tier). Retry, or pick another model. |
| *"AI rate limit reached"* | Free-tier limit. Wait a minute. |
| *"Couldn't read that post …"* | Instagram/TikTok refused it, or yt-dlp needs an update. The app updates yt-dlp once and retries by itself; you can also tap **Settings → Update now**. Otherwise use **Paste text**. |
| *"Couldn't download the video …"* | The post only has separate video/audio streams (the app can't merge them), or the video is over 80 MB. Use **Paste text**. |
| *"No connection"* / *"Can't reach Gemini"* | Check the phone's internet connection, then **Retry**. |
| No "Recipe ready" notification | Allow notifications for CookinStash in Android Settings → Apps. |
| `adb devices` shows **unauthorized** | Unlock the phone and accept the "Allow USB debugging?" popup. Replug if it doesn't appear. |
| `adb devices` shows nothing | Try another cable (some are charge-only), set USB mode to *File transfer*, check USB debugging is on. |
| App doesn't install: *INSTALL_FAILED_NO_MATCHING_ABIS* | The phone or emulator is 32-bit. Release builds are arm64 only; use a 64-bit device or the debug build on an x86_64 emulator. |
| Gradle: *SDK location not found* | Create `android/local.properties` with `sdk.dir=…` (see 4b). |
| Gradle: wrong Java version | Use JDK 17 or 21 (`java -version`). In Android Studio: *Settings → Build Tools → Gradle → Gradle JDK*. |

---

## 8. Contributing workflow

1. Create a branch: `git switch -c my-change`
2. Make changes, run the tests (step 5), try it on a phone.
3. Commit and push: `git push -u origin my-change`
4. Open a Pull Request on GitHub and describe what you changed and how you tested it.

Never commit API keys, keystores or APKs. They're already in `.gitignore`.
All contributions are licensed under the **GNU GPL v3** (see [LICENSE](../LICENSE)).

---

## 9. Publishing a release (APK on GitHub)

GitHub Actions (`.github/workflows/android.yml`) builds the APK for you:

- **Every push and pull request:** runs the unit tests and builds the APK. Download it from the run's
  page on the **Actions** tab, under *Artifacts*. They're signed with the release key when the
  secrets below are set, otherwise with a throwaway key.
- **Publishing a release:** builds the APK signed with the release key and publishes it on the
  **Releases** page, with the matching section of `CHANGELOG.md` as release notes. Start it with the
  **Run workflow** button (below) or by pushing a version tag such as `v0.2.0`.

### One time: create the release signing key

Android only installs an update over an existing app if both are signed with the **same key**, so every
release must use one permanent key. Create it on your computer (not in the repo folder):
```bash
keytool -genkeypair -v -keystore ~/recipe-saver-release.jks -alias recipe-saver -keyalg RSA -keysize 4096 -validity 10000
```
It asks for a password and a name. **Back up the `.jks` file and the password** (e.g. in a password
manager). If you lose them, users have to uninstall the app (and lose their recipes) to get updates.

Then on GitHub: **Settings → Secrets and variables → Actions → New repository secret**, and add:

| Secret | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Output of `base64 -w0 ~/recipe-saver-release.jks` (macOS: `base64 -i ~/recipe-saver-release.jks`) |
| `RELEASE_KEYSTORE_PASSWORD` | The keystore password |
| `RELEASE_KEY_ALIAS` | `recipe-saver` |
| `RELEASE_KEY_PASSWORD` | The key password (the same as the keystore password unless you chose another) |

A tag build without these secrets stops with an error instead of publishing a wrongly signed APK.

### Each release

1. In `android/app/build.gradle.kts`, raise `versionCode` by 1 and set `versionName` (e.g. `"0.3.0"`).
2. Add a `## [0.3.0] - <date>` section at the top of `CHANGELOG.md`. It becomes the release notes.
3. Merge to `main`.
4. On GitHub: **Actions → Android build → Run workflow**. Leave the branch on `main`, tick
   **Publish a release**, and click **Run workflow**.
5. About 6 minutes later, `cookinstash-v0.3.0.apk` is on the **Releases** page, with a new tag `v0.3.0`.

From the terminal, pushing the tag does the same:
```bash
git fetch origin && git tag -a v0.3.0 origin/main -m "CookinStash 0.3.0" && git push origin v0.3.0
```
The tag must match `versionName`, or the build stops. A version that's already released can't be
published again: raise the version first.
