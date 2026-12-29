# Changelog

All notable changes to CookinStash (formerly Recipe Saver). Versions follow [Semantic Versioning](https://semver.org/).
The newest version is at the top. Each section below is used as the GitHub Release notes.

## [Unreleased]

### Fixed
- Switching between System, Light and Dark no longer changes the height of the setting or moves what is below it, also with a larger font

## [0.9.0] - 2026-12-27

### Added
- Export all your recipes, categories and pictures into one backup file, and import them again, for example on a new phone
- The title on Home shows the category you picked
- Amounts like "1–3 cloves" are shown as a real range, and both numbers change with the servings, also in recipes you already have
- In Edit, you can type a range like "1-3" as an amount

### Changed
- When a video takes long to load, the app now tells you that slow internet can be the reason
- "My recipes" is now "My stash", and its full stop is a little egg yolk that hops when you add a recipe
- Picking another app color now spreads it over the screen like paint
- The app colors in the settings no longer have a description under them

### Fixed
- Links from sites that only look like YouTube, TikTok or Instagram are no longer treated as the real ones
- Getting a recipe can no longer hang forever when the video download is stuck
- If an import is interrupted, the uploaded video is deleted from Google the next time the app cleans up, instead of staying there for up to two days
- Videos left over from interrupted imports no longer take up space on your phone
- Closing the settings with a Gemini key or model you haven't saved now asks before throwing it away, and turning the phone keeps what you typed
- Deleting the category you're looking at now shows all your recipes again instead of an empty list
- Your saved Gemini key no longer gets lost when your phone can't read it for a moment
- While your Gemini key is shown in the settings, it no longer appears in screenshots and the recent apps view
- Edit now tells you when it can't read an amount, instead of saving it as empty
- An amount like "1,000" is no longer saved as 1
- Edit now tells you when you enter 0 servings, instead of saving it
- Picking another app color no longer makes the settings jump and show things twice for a moment

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.8.2...v0.9.0

## [0.8.2] - 2026-12-21

### Fixed
- Saving a recipe in Edit no longer changes amounts you didn't touch
- Amounts show more precisely, for example 12½ cups instead of 13, and small amounts no longer show as 0
- Metric units that are written out, like "Gramm" or "liters", now show decimals instead of fractions
- Leaving Edit with unsaved changes now asks before throwing them away
- Tapping Save twice no longer saves a new recipe twice

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.8.1...v0.8.2

## [0.8.1] - 2026-12-15

### Changed
- On a recipe, the categories now sit closer to the author line when they move to their own line

### Fixed
- The settings sheet no longer gets stuck on screen if you touch it while it's closing
- Renaming a category to a name that's already taken no longer crashes the app, and the app now tells you when a name is taken

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.8.0...v0.8.1

## [0.8.0] - 2026-12-11

### Added
- Search, the view switch and settings now live in a floating glass bar at the bottom, in easy reach of your thumb

### Changed
- CookinStash now needs Android 12 or newer
- The categories now stay at the top while you scroll, with the category button right next to them
- Settings now slides up as a glass sheet over your recipes, and you can swipe it down to close it
- Adding a recipe now opens a small card right above the + button
- Your categories now open in a card that drops down from the category button

### Fixed
- On a recipe, a long author name no longer leaves a stray dot at the end of the line
- Ticked ingredients now stay ticked when you leave a recipe and come back

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.7.2...v0.8.0

## [0.7.2] - 2026-12-03

### Changed
- When Gemini is briefly busy, the app now tries again by itself instead of showing an error right away

### Fixed
- Recipe pictures are now kept on your phone, so they no longer disappear after a while, and older recipes get their pictures back where possible
- The recipe page no longer turns see-through for a moment when you switch between ingredients and steps
- The recipe page no longer jumps up when you switch between ingredients and steps while scrolled down
- Switching categories no longer makes the recipe cards blink, they now change gently one row after another
- Opening a recipe is now as smooth as going back: the picture grows evenly and the page slides up

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.7.1...v0.7.2

## [0.7.1] - 2026-11-20

### Changed
- Closing a recipe is smoother: the text slides down while the picture goes back to its card

### Fixed
- The recipe picture no longer flashes white for a moment when you go back to the home screen

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.7.0...v0.7.1

## [0.7.0] - 2026-11-17

### Added
- Animations across the app: recipes open from their picture, screens slide in and out, cards move into place when you switch the view, and numbers roll when you change servings
- A fried egg from the app icon now shows how far the app is while it reads a video

### Changed
- Changing the color or the mode in Settings: the new colors spread out in a circle from where you tapped
- Choosing a category slides the list sideways, like switching between ingredients and steps
- Checking off ingredients is smoother, and errors slide in calmly instead of popping up
- The "Add recipe" button gets smaller while you scroll down, so it covers less of your recipes
- If you've turned off animations on your phone, CookinStash follows that setting

### Fixed
- Recipe: the page can be scrolled up over the whole picture and stays where you leave it

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.6.0...v0.7.0

## [0.6.0] - 2026-11-16

### Added
- Settings: choose the app's color. Seven new colors next to the CookinStash green and your wallpaper colors: Rose water, Tomato, Tangerine, Blueberry, Lavender, Cocoa and Pepper (#27)
- Settings: choose light or dark mode, or let the app follow your phone

### Changed
- The "Use my wallpaper colors" switch is now the "Wallpaper" color in the new picker. If you had it turned on, it stays on
- The status bar and navigation bar now match the app's light or dark mode, also when it differs from your phone's

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.5.0...v0.6.0

## [0.5.0] - 2026-11-13

### Added
- New "Cookbook" look across the whole app: warm colors, big recipe pictures and serif headings (#21)
- Home: switch between big cards and a compact grid
- Add recipe: the loading screen now shows what is happening step by step, and tells you that you can leave the app while it works
- Settings: "Use my wallpaper colors" switch (Android 12 and newer), off by default
- Recipes without a picture, or whose picture can't be loaded, show their first letter instead of an empty box

### Changed
- CookinStash now uses its own green and yellow on every Android version instead of the wallpaper colors
- Categories and Settings are one tap away from the home screen instead of hidden in a menu
- Recipe screen: the picture is larger, and Ingredients / Steps is a clearer switch
- Bigger buttons and stronger text contrast for easier reading, in light and dark mode

### Fixed
- The screen now stays on as soon as you open the Steps tab, not only after scrolling to the end of a long recipe

**Full Changelog**: https://github.com/masam9/CookinStash/compare/v0.4.0...v0.5.0

## [0.4.0] - 2026-11-12

An important update: please install it before December 1, when Google switches off the old
AI model CookinStash used until now.

### ✨ What's new
- **Works with Google's current AI.** CookinStash now uses Gemini 3.5 Flash-Lite by default, a
  fast model, so getting recipes works again for everyone, including people with a new Gemini key.
- **Keeps working on its own.** When Google retires an AI model, the app now switches to the
  newest one by itself and lets you know. No more broken app until the next update.
- **See which AI you're using.** Settings now shows the model in use, so it's always clear
  what's running.

### 🐞 Fixes
- **Cleaner model list.** "Load all models for my key" no longer shows models that can't read
  recipes, like image or voice models.

### 📲 How to update
Download `cookinstash-v0.4.0.apk` below on your phone and open it. It installs over your current
version, and your saved recipes and Gemini key stay.

## [0.3.2] - 2026-11-11

A small update that makes errors easier to understand, especially for YouTube links.

### ✨ What's new
- **See what went wrong.** When getting a recipe fails on the *Add recipe* screen, the error now
  has a **Details** button. Tap it to see the exact message from Google, and tap **Copy** to send
  it to someone who's helping you.

### 🐞 Fixes
- **No more misleading "model not found".** The app sometimes showed this even when the AI model
  had nothing to do with the problem. Now it tells you what really happened, for example when
  Gemini isn't available in your country, or when it's just busy for a moment.
- **YouTube recipes work more often.** If the AI can't watch a YouTube video but the recipe is
  already in the description, you now get the recipe instead of an error.

### 📲 How to update
Download `cookinstash-v0.3.2.apk` below on your phone and open it. It installs over your current
version, and your saved recipes and Gemini key stay.

## [0.3.1] - 2026-11-10

### New
- **A fresh new look.** CookinStash has a new app icon: a sunny fried egg on a green background.
  You'll spot it faster on your home screen.
- **Matches your phone's style.** If you use themed icons (Android 13 and newer), the icon now
  changes colour to match your wallpaper, like your other apps.

Just install the update over your current version. Your saved recipes and settings stay.

## [0.3.0] - 2026-11-09

### New
- **No server or PC needed any more.** CookinStash now reads the post and asks Gemini right on your
  phone. The "Recipe server" and "App token" settings are gone; all you need is your Gemini API key
  in Settings.
- **Keeps working when you leave the app.** Share a video, go straight back to TikTok or Instagram,
  and a notification tells you when the recipe is ready (tap it to open the recipe). If it fails, the
  notification says why, and tapping it opens *Add recipe* with the link filled in.
- **yt-dlp updates itself** (the part that reads Instagram/TikTok/YouTube posts): at most once a
  day on Wi-Fi, and once more automatically if a post can't be read. *Settings → Video reader*
  shows the version and has an **Update now** button.
- Faster for TikTok/Instagram: the video download starts while the caption is still being read.

### Changed
- **Bigger app:** about 27 MB instead of 7 MB, because yt-dlp and Python now come with it.
- **64-bit phones only** (arm64). Practically every phone from the last years is fine.
- When the AI has to watch a TikTok/Instagram video, your phone downloads a small copy (at most
  80 MB, 480p preferred) and sends it to Gemini, using mobile data if you're not on Wi-Fi. It's deleted
  right afterwards.
- **Some videos can't be read any more** because they only exist as separate video and audio streams,
  which the app can't merge. You get a clear error and can use **Paste text** or **Type it myself**.
  YouTube isn't affected.
- On Android 13+ the app asks once, at your first share, whether it may show notifications.

### Install
1. Download `cookinstash-v0.3.0.apk` below on your phone and open it. It installs over v0.2.0 and
   keeps your recipes, categories and Gemini key.
2. Check **⋮ → Settings**: your Gemini key should still be there. The old server settings are
   removed automatically.
3. You can stop the recipe server on your computer; it isn't used any more.

## [0.2.0] - 2026-11-06

### New
- **New name: CookinStash.** The app was called Recipe Saver. Your saved recipes and settings stay.
- **Your own Gemini API key, saved in the app.** Go to **⋮ → Settings → Gemini AI**, paste your key once
  and tap **Save**. It stays saved, so you don't paste it again when you open the app.
- **Pick any Gemini model.** Choose from the list, type any model id, or tap **Load all models for my key**
  to see every Gemini model your key can use, straight from Google.
- The recipe server uses the key and model from the app for each request, and falls back to its own
  `.env` settings when they're empty.

### Security
- The API key is encrypted on the phone with the Android Keystore and is left out of phone backups.
  After moving to a new phone, paste the key once more.

### Fixes and improvements
- Clearer errors: "No Gemini API key" now says where to add one, and a wrong model name says
  "model wasn't found" instead of a generic failure.
- The Settings screen scrolls, so everything fits on small phones.

### Install
1. Download `cookinstash-v0.2.0.apk` below on your phone and open it.
   Allow "Install unknown apps" for your browser or Files app if asked.
2. **Coming from v0.1 that you built yourself?** That copy was signed with a different key, so Android
   will say the app conflicts. Uninstall it first. This deletes recipes saved in the app, so copy
   anything you need before uninstalling. Later releases install over this one and keep your recipes.
3. Open **⋮ → Settings**, add your Gemini API key and recipe server address, and tap **Save**.

The recipe server (`backend/`) needs updating too: pull this version and restart it.

## [0.1.0] - 2026-11-02

First version: share a cooking post from Instagram, TikTok or YouTube and get the recipe with ingredients
first. Ingredient checklist, servings calculator, steps, categories, search by ingredient, editing, and a
paste-text fallback.
