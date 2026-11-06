# Changelog

All notable changes to CookinStash (formerly Recipe Saver). Versions follow [Semantic Versioning](https://semver.org/).
The newest version is at the top. Each section below is used as the GitHub Release notes.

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
