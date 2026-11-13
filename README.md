# 🍝 CookinStash

**Share a cooking video from Instagram, TikTok or YouTube and get the recipe, ingredients first.**

Recipes on social media are hard to use later. The ingredients are buried in a long caption,
only shown on screen, or only said out loud in the video. Then the post gets lost among your
saved items. CookinStash turns the post into a clean recipe card on your phone, with a
ticking checklist of ingredients, a servings calculator and your own categories.

> **Status:** early version (v0.3), everything runs on the phone. Built for personal use.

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
| Send the shopping list to someone | On a recipe tap the **share** icon (top right), or the **copy** icon next to the servings. |
| Put a recipe in a category | On a recipe tap the categories under the title (or **Add to category**). |
| Manage categories | Home screen → **tag** icon (top right). |
| Switch between big cards and a grid | Home screen → the first icon (top right). |
| Fix a mistake | On a recipe tap the **pencil** icon. |
| Find a recipe | Search on the home screen by name or ingredient, or tap a category chip. |
| The post couldn't be read | Tap **Paste text** and paste the caption, or **Type it myself**. |
| Delete a recipe | On a recipe tap **⋮ → Delete**. |

**How long does it take?** About 5–10 s when the recipe is in the caption. About 20–40 s when the AI has to
watch the video.

## How it works

Everything runs on your phone. There is no server and no computer involved.

```
 Phone (Android app)                                              Google Gemini
 ───────────────────                                              ─────────────
 Share link → yt-dlp on the phone reads the caption
           → ask Gemini for the recipe (REST, your own key) ────▶ structured JSON
           → caption had no recipe?
               YouTube: send the video URL ─────────────────────▶ watches video
               TikTok/Instagram: yt-dlp downloads a small mp4,
               send it, delete it afterwards ───────────────────▶ watches video
 → save in Room (SQLite, on the phone)
```

- **`android/`**: the app (Kotlin, Jetpack Compose, Material 3, Room, OkHttp, WorkManager, Coil),
  with [yt-dlp](https://github.com/yt-dlp/yt-dlp) running on the phone through
  [youtubedl-android](https://github.com/JunkFood02/youtubedl-android).
- The import keeps running when you go back to TikTok or Instagram right after sharing. A
  notification tells you when the recipe is ready.
- yt-dlp updates itself inside the app (at most once a day, on Wi-Fi), so a site change doesn't
  need a new app version.

## Getting started

1. Install the APK from the [Releases page](https://github.com/masam9/CookinStash/releases) on your phone.
2. Get a free Gemini API key at **https://aistudio.google.com/apikey**.
3. Open CookinStash → **Settings** icon (top right), paste the key, pick a model and tap **Save**.
4. Share a cooking video to CookinStash.

Want to build it yourself? **[docs/SETUP.md](docs/SETUP.md)** walks you through it from scratch.

## Limitations

- **Instagram and TikTok sometimes block downloads.** Use *Paste text* when that happens. If links
  from a site stop working, try **Settings → Update now** (updates yt-dlp).
- **Some videos can't be downloaded** because they only exist as separate video and audio
  streams, which the app can't merge (it has no ffmpeg, to keep it small). You get a clear error
  and can use *Paste text*. YouTube isn't affected.
- **Mobile data:** when the AI has to watch a TikTok/Instagram video, the app downloads a small
  copy (480p preferred, at most 80 MB) and sends it to Gemini. It's deleted right after.
- **64-bit phones only** (arm64). Practically every phone from the last years is fine.
- **Private posts** can't be read.
- **AI mistakes happen.** Check amounts before cooking. Recipes the AI wasn't sure about show a yellow warning box.
- **Free Gemini tier:** limited requests per minute. Google may use free-tier inputs to improve its models.
  The app only sends public post content.

## Decisions

The move from a server to the phone (v0.3.0) is planned in
[docs/ON_DEVICE_PLAN.md](docs/ON_DEVICE_PLAN.md), including why videos up to 15 MB are sent inline,
why there's no ffmpeg, and why the server was removed rather than kept as an option.

## Roadmap

- Shopping list that merges ingredients from several recipes (2 onions + 1 onion = 3 onions)
- "What can I cook?" from the ingredients you have
- Metric ⇄ US unit conversion
- Optional own server (restore from `v0.2.0`)
- Backup / sync between devices

See [docs/PLAN.md](docs/PLAN.md) for the full plan.

## Credits

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) (Unlicense) reads the posts and downloads the videos.
- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (GPL-3.0) runs yt-dlp and Python on Android.
- [Fraunces](https://github.com/undercasetype/Fraunces) (SIL Open Font License 1.1, see [docs/licenses/OFL.txt](docs/licenses/OFL.txt)) is the font of the headings. The app bundles a static SemiBold cut of it.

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
