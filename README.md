# 🍝 CookinStash

**Share a cooking video from Instagram, TikTok or YouTube and get the recipe, ingredients first.**

Recipes on social media are hard to use later. The ingredients are buried in a long caption,
only shown on screen, or only said out loud in the video. Then the post gets lost among your
saved items. CookinStash turns the post into a clean recipe card on your phone, with a
ticking checklist of ingredients, a servings calculator and your own categories.

> **Status:** early version (v0.2), working end-to-end on a real phone. Built for personal use.

---

## Features

- **Share straight from the app you're in.** Tap *Share → CookinStash* in Instagram, TikTok or YouTube.
  You can also paste a link (a link you copied is filled in for you).
- **Ingredients first.** Every ingredient is split into amount, unit, name and note (e.g. *3 clove garlic, minced*),
  grouped by section (*For the sauce*, *For the dough*).
- **Checklist.** Tick ingredients off while shopping or cooking.
- **Servings calculator.** Tap − / + and every amount is recalculated (with readable fractions like ½ and ⅓).
- **Copy / share the ingredient list** as text, e.g. into your notes or a chat.
- **Steps tab.** Numbered steps, and the screen stays awake while you cook.
- **Reads the video, not just the caption.** If the caption only says *"recipe in the video 👀"*, the AI watches
  the video and picks up ingredients that are spoken or shown on screen.
- **Your library.** Search by recipe name *or ingredient* ("what can I make with chicken?").
- **Categories.** Breakfast, Lunch, Dinner, Dessert… Make your own, rename, reorder. A recipe can be in several.
- **Edit anything.** Fix what the AI got wrong, or type a recipe in yourself.
- **Never a dead end.** If a post can't be read, paste the caption text and the ingredients are still extracted.
- **Works offline after saving.** Saved recipes live on your phone.
- **Your own Gemini key and model.** Save your API key once in Settings and pick any Gemini model
  (the app can list every model your key can use).

## How to use the app

| I want to… | Do this |
|---|---|
| Save a recipe from a video | In Instagram / TikTok / YouTube tap **Share → CookinStash**. Wait a few seconds. The recipe opens. |
| Save from a link | Open CookinStash, tap **Add recipe**, paste the link, tap **Get recipe**. |
| Change the number of servings | On a recipe, use **−** / **+** next to "servings". All amounts update. |
| Tick off ingredients | Tap an ingredient. **Uncheck** clears all ticks. |
| Send the shopping list to someone | On a recipe tap the **share** icon (top right), or **Copy**. |
| Put a recipe in a category | On a recipe tap **+ Add to category** (or **Change**). |
| Manage categories | Home screen → **⋮ → Categories**. |
| Fix a mistake | On a recipe tap the **pencil** icon. |
| Find a recipe | Search on the home screen by name or ingredient, or tap a category chip. |
| The post couldn't be read | Tap **Paste text** and paste the caption, or **Type it myself**. |
| Delete a recipe | On a recipe tap **⋮ → Delete**. |

**How long does it take?** About 5–10 s when the recipe is in the caption. About 20–40 s when the AI has to
watch the video.

## How it works

```
 Phone (Android app)                    Recipe server (Python)                     Google Gemini
 ───────────────────                    ──────────────────────                     ─────────────
 Share link ──────── POST /extract ───▶ 1. read caption with yt-dlp
                                        2. ask Gemini for the recipe ───────────▶ structured JSON
                                        3. caption had no recipe?
                                           → YouTube: send the video link ──────▶ watches video
                                           → TikTok/Instagram: download small
                                             video, upload, delete after ───────▶ watches video
 Saves recipe locally ◀── recipe JSON ──
 (Room / SQLite)
```

- **`android/`**: the app (Kotlin, Jetpack Compose, Material 3, Room, Retrofit, Coil).
- **`backend/`**: the recipe server (Python, FastAPI, yt-dlp, Google Gen AI SDK).
  It runs the tools that can't run on Android. The Gemini key can live in the server's `.env`
  or be saved in the app's Settings (the app then sends it to the server with each request).

The server must be running somewhere the phone can reach: your computer (via USB or Wi-Fi)
or a cloud host.

## Getting started

New here? **[SETUP.md](SETUP.md)** walks you through everything from scratch: what to install,
getting a free Gemini API key, running the server, building the app and putting it on your phone.

Quick version (for people who've done this before):

```bash
# server
cd backend && python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
cp .env.example .env   # add GEMINI_API_KEY, or set the key in the app's Settings
.venv/bin/uvicorn app.main:app --host 0.0.0.0 --port 8000

# app (phone connected with USB debugging)
cd android && ./gradlew installDebug
adb reverse tcp:8000 tcp:8000   # app → Settings → server: 127.0.0.1:8000
```

## Limitations

- **Instagram and TikTok sometimes block downloads**, especially from cloud servers. Use *Paste text* when that happens.
- **Private posts** can't be read.
- **AI mistakes happen.** Check amounts before cooking. Recipes the AI wasn't sure about show a yellow warning box.
- **Free Gemini tier:** limited requests per minute. Google may use free-tier inputs to improve its models.
  The server only sends public post content.
- The server currently runs on your own computer. A permanent online server is planned.

## Roadmap

- Shopping list that merges ingredients from several recipes (2 onions + 1 onion = 3 onions)
- "What can I cook?" from the ingredients you have
- Metric ⇄ US unit conversion
- Hosted server, so no computer is needed
- Backup / sync between devices

See [docs/PLAN.md](docs/PLAN.md) for the full plan.

## Credits

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) (Unlicense) reads the posts and downloads the videos.
- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (GPL-3.0) runs yt-dlp and Python on Android.

## License

Copyright © 2026 masam9

This program is free software: you can redistribute it and/or modify it under the terms of the
**GNU General Public License** as published by the Free Software Foundation, either **version 3** of
the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but **WITHOUT ANY WARRANTY**;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
See the [LICENSE](LICENSE) file for the full text.

Recipes and videos belong to their creators. CookinStash stores a personal copy for your own
cooking and always links back to the original post.
