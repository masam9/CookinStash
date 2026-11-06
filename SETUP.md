# Developer setup

This guide takes you from a fresh computer to the app running on your phone. It assumes **no prior
Android or Python experience**. If you've done this before, the [README](README.md#getting-started)
has a 6-line quick version.

Plan for about **45–60 minutes** the first time (mostly downloads).

---

## 0. What you're setting up

The project has two parts that talk to each other:

| Part | Folder | Language | Runs on | Job |
|---|---|---|---|---|
| **Recipe server** | `backend/` | Python | your computer | Reads the post, asks Gemini (Google's AI) for the recipe |
| **Android app** | `android/` | Kotlin | your phone | Share target, recipe library, ingredients checklist |

The phone sends a link to the server, and the server sends back the recipe. So **the server has to be
running** whenever you add a recipe. Viewing saved recipes works without it.

---

## 1. Prerequisites

### What you need

| Thing | Why | Check if you already have it |
|---|---|---|
| A computer with **Linux, macOS or Windows** | Runs the server and builds the app | n/a |
| ~**10 GB free disk space** | Android SDK + Gradle caches | n/a |
| **Git** | Downloads the code | `git --version` |
| **Python 3.11 or newer** | Runs the server | `python3 --version` (Windows: `py --version`) |
| **ffmpeg** | Merges video+audio when the AI needs to watch a video | `ffmpeg -version` |
| **Java JDK 17 or 21** | Builds the Android app | `java -version` |
| **Android SDK** | Builds the Android app | Comes with Android Studio |
| An **Android phone** (Android 8.0+) and a **USB cable**, *or* an emulator | To run the app | n/a |
| A **Google account** | For the free Gemini API key | n/a |

> **Terminal** = the text window where you type commands. On macOS: *Terminal* app. On Windows:
> *PowerShell*. On Linux: your terminal emulator. Commands in this guide go there, one line at a time.

### Install them

<details>
<summary><b>🐧 Linux (Ubuntu / Debian)</b></summary>

```bash
sudo apt update
sudo apt install -y git python3 python3-venv python3-pip ffmpeg openjdk-21-jdk
```
Arch: `sudo pacman -S git python ffmpeg jdk21-openjdk`
</details>

<details>
<summary><b>🍎 macOS</b></summary>

Install [Homebrew](https://brew.sh) first (copy the one-line command from its homepage), then:
```bash
brew install git python ffmpeg openjdk@21
```
</details>

<details>
<summary><b>🪟 Windows</b></summary>

Open PowerShell and run:
```powershell
winget install Git.Git Python.Python.3.12 Gyan.FFmpeg Microsoft.OpenJDK.21
```
Close and reopen PowerShell afterwards so the new programs are found.
In the commands below, use `py` instead of `python3`, and `.venv\Scripts\` instead of `.venv/bin/`.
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
git clone https://github.com/masam9/recipe-saver.git
cd recipe-saver
```
(Use the green **Code** button on the GitHub page to copy the exact URL. The repository is private,
so you need to be added as a collaborator and logged in, e.g. with `gh auth login`.)

---

## 3. Get a free Gemini API key

1. Go to **https://aistudio.google.com/apikey** and sign in with your Google account.
2. Click **Create API key** and copy it with the copy button.
3. Treat it like a password: **never commit it, never paste it in chats or issues.**

> The free tier is enough for testing. Google may use free-tier inputs to improve its models;
> the server only sends public post content.

---

## 4. Run the recipe server

```bash
cd backend
python3 -m venv .venv                       # creates an isolated Python environment
.venv/bin/pip install -r requirements.txt   # installs FastAPI, yt-dlp, google-genai…
cp .env.example .env                        # your private settings file (git-ignored)
```

You can put your key in the app instead (**⋮ → Settings → Gemini API key**, see step 6) and leave
`GEMINI_API_KEY` empty here. Otherwise put your key into `.env`. Either open it in any text editor and fill in `GEMINI_API_KEY=`,
or (Linux/macOS) paste it without it showing on screen:
```bash
read -rsp "Paste Gemini key: " k && printf 'GEMINI_API_KEY=%s\nAPP_TOKEN=\n' "$k" > .env && chmod 600 .env
```

Start the server:
```bash
.venv/bin/uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```
Leave this terminal open. `--reload` restarts the server when you change Python code. After changing `.env`,
stop the server with **Ctrl+C** and start it again.

**Check it works**, in a second terminal:
```bash
curl localhost:8000/health
# {"ok":true,"model":"gemini-2.5-flash"}

curl -s localhost:8000/extract-text -H 'content-type: application/json' \
  -d '{"text":"Pancakes for 4: 250g flour, 2 eggs, 1½ cups milk, pinch of salt. Whisk and fry."}'
```
You should get JSON with the ingredients. The interactive API docs are at **http://localhost:8000/docs**.

### `.env` settings

| Variable | Required | Meaning |
|---|---|---|
| `GEMINI_API_KEY` | no, if the key is set in the app | Your key from step 3. A key saved in the app takes priority. |
| `APP_TOKEN` | no | If set, the app must send the same value (Settings → App token). Use it if the server is reachable by others. |
| `GEMINI_MODEL` | no | Defaults to `gemini-2.5-flash`. A model picked in the app takes priority. Newer models may be "overloaded" on the free tier. |

---

## 5. Build the app and put it on your phone

### 5a. Prepare the phone (one time)

1. **Settings → About phone → Software information** → tap **Build number** 7 times. This unlocks *Developer options*.
   (Wording varies a bit by brand; search "build number" in Settings.)
2. **Settings → Developer options** → turn on **USB debugging**.
3. Connect the phone with USB. A popup **"Allow USB debugging?"** appears: tick **Always allow** and tap **Allow**.

### 5b. Build and install

**With Android Studio:** *File → Open* → choose the **`android`** folder (not the repo root). Wait for
"Gradle sync" to finish (bottom bar, a few minutes the first time). Pick your phone in the device
dropdown at the top and press the green **▶ Run** button.

**From the terminal:**
```bash
cd android
./gradlew installDebug          # Windows: .\gradlew.bat installDebug
```
The first build downloads Gradle and libraries and takes a few minutes.

> Gradle needs to know where the Android SDK is. Android Studio handles this. On the command line, either set
> `ANDROID_HOME`, or create `android/local.properties` with `sdk.dir=/path/to/Android/Sdk`.

### 5c. Connect the app to the server

The easiest and safest way is over the **USB cable**, which needs no Wi-Fi or firewall changes:
```bash
adb reverse tcp:8000 tcp:8000
```
(`adb` lives in `<Android SDK>/platform-tools/`. Add that folder to your PATH, or use the full path.)

Then in the app: **⋮ → Settings → Recipe server address** → `127.0.0.1:8000` → **Save**.

`adb reverse` is lost when you unplug the phone; run it again after replugging.

### Gemini key and model in the app

In **⋮ → Settings → Gemini AI**:

1. Paste your key into **Gemini API key** (tap **Show** to check it).
2. Pick a **Gemini model**, or tap **Load all models for my key** to list every Gemini model your key can
   use, straight from Google. You can also type any model id.
3. Tap **Save**. The key and model stay saved on the phone, so you only do this once.
   The key is encrypted with the Android Keystore and left out of phone backups, so after
   moving to a new phone you paste it once more.

The app sends them to your recipe server with each request (`X-Gemini-Key` / `X-Gemini-Model` headers),
and the server uses them instead of `.env`. Leave them empty to use the server's own key and model.

<details>
<summary>Other ways to connect</summary>

- **Emulator:** server address `10.0.2.2:8000` (the emulator's name for your computer).
- **Same Wi-Fi:** server address `<your computer's IP>:8000`. Find the IP with `ip -4 addr` (Linux),
  `ipconfig getifaddr en0` (macOS) or `ipconfig` (Windows). Your firewall must allow incoming port 8000
  from your local network, and you should set an `APP_TOKEN`.
</details>

### 5d. Try it

Open a recipe video on YouTube → **Share → CookinStash**. The recipe should open within a few seconds.

---

## 6. Run the tests

```bash
cd android && ./gradlew testDebugUnitTest     # unit tests: amount scaling, fraction parsing, link parsing
```
Results: `android/app/build/reports/tests/testDebugUnitTest/index.html`.

---

## 7. Project layout

```
backend/
  app/main.py        HTTP API: /extract, /extract-text, /health; caption → video fallback
  app/fetch.py       find + clean the link, read caption (yt-dlp), download video
  app/llm.py         Gemini calls: text, YouTube URL, uploaded video → structured recipe
  app/schemas.py     JSON shapes shared with the app
android/app/src/main/java/com/sabri/recipes/
  MainActivity.kt    receives shared links (share sheet)
  data/db/           Room database: recipes, ingredients, categories
  data/remote/       Retrofit client for the recipe server
  data/RecipeRepository.kt   one place the screens get/save data
  domain/            pure logic: scaling, fraction formatting/parsing, URL parsing (unit-tested)
  ui/                Compose screens: home, add, recipe, edit, categories, settings
```

---

## 8. Troubleshooting

| Problem | Fix |
|---|---|
| App: *"Can't reach the recipe server"* | Is the server running (`curl localhost:8000/health`)? Using USB: run `adb reverse tcp:8000 tcp:8000` again. Using Wi-Fi: your firewall is probably blocking port 8000, so use USB instead. |
| App: *"Invalid URL host"* | Re-enter the server address in Settings. Phone keyboards sometimes insert a space. The field shows what will be saved. |
| *"No Gemini API key"* | Add your key in the app (Settings → Gemini API key), or fill in `backend/.env` and restart the server. |
| *"Gemini model … wasn't found"* | The model id is wrong or not available for your key. Tap **Load all models for my key** in Settings and pick one. |
| *"The Gemini API key was rejected"* | Copy the key again from aistudio.google.com/apikey using the copy button. |
| *"AI service error (503)"* | The model is overloaded (common for the newest models on the free tier). Retry, or use `gemini-2.5-flash`. |
| *"AI rate limit reached"* | Free-tier limit. Wait a minute. |
| *"Couldn't read that post … blocked"* | Instagram/TikTok refused the download. Use **Paste text** in the app. Updating yt-dlp often helps: `.venv/bin/pip install -U yt-dlp`. |
| `adb devices` shows **unauthorized** | Unlock the phone and accept the "Allow USB debugging?" popup. Replug if it doesn't appear. |
| `adb devices` shows nothing | Try another cable (some are charge-only), set USB mode to *File transfer*, check USB debugging is on. |
| Gradle: *SDK location not found* | Create `android/local.properties` with `sdk.dir=…` (see 5b). |
| Gradle: wrong Java version | Use JDK 17 or 21 (`java -version`). In Android Studio: *Settings → Build Tools → Gradle → Gradle JDK*. |

---

## 9. Contributing workflow

1. Create a branch: `git switch -c my-change`
2. Make changes, run the tests (step 6), try it on a phone.
3. Commit and push: `git push -u origin my-change`
4. Open a Pull Request on GitHub and describe what you changed and how you tested it.

Never commit `.env`, API keys, keystores or APKs. They're already in `.gitignore`.
All contributions are licensed under the **GNU GPL v3** (see [LICENSE](LICENSE)).

---

## 10. Publishing a release (APK on GitHub)

GitHub Actions (`.github/workflows/android.yml`) builds the APK for you:

- **Every push and pull request:** runs the unit tests and builds the APK. Download it from the run's
  page on the **Actions** tab, under *Artifacts*. These test builds use a throwaway key.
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
