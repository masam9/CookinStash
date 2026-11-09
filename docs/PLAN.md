# CookinStash: Android App Plan

> **v0.3.0:** the backend part of this plan (the Python recipe server) was replaced by on-device
> extraction: yt-dlp and the Gemini calls now run in the app. See [ON_DEVICE_PLAN.md](ON_DEVICE_PLAN.md).
> The server is still in the git history at tag `v0.2.0`.

> Original planning document. The AI provider was later switched from Claude to Gemini (multimodal, free tier), which also covers the "recipe only spoken in the video" case.

## Context
Recipes found on Instagram Reels, TikTok and YouTube are hard to use later. The ingredients sit in a long caption, or are only said out loud in the video, and the post gets lost among your saved items.

This app fixes that. You share or paste a link, and the app turns it into a clean, saved recipe. The **ingredient list comes first**, followed by the steps. You can sort recipes into categories, and you can build a shopping list from the ingredients.

**Core loop:** Share link → app extracts recipe → see ingredients → save to a category → cook or shop from it.

---

## 1. Features

### MVP (v1)
1. **Add a recipe by link**
   - Share from Instagram, TikTok or YouTube straight into the app with the Android share sheet.
   - Or paste a link into an "Add" field. The app also offers a link it finds on the clipboard.
2. **Automatic extraction.** The app returns:
   - title
   - thumbnail
   - servings
   - prep/cook time
   - **ingredients** (quantity, unit, name, note)
   - steps
   - a link back to the source
3. **Ingredients screen (the main feature)**
   - A checklist you can tick off while shopping or cooking.
   - A servings scaler (−/+) that recalculates every quantity.
   - Ingredients grouped by section ("For the sauce", "For the dough").
   - Copy or share the list as text.
4. **Save and organize**
   - Save the recipe to the on-device library.
   - Create categories (Breakfast, Dinner, Dessert, Meal prep…). A recipe can belong to several.
   - Search by title or ingredient.
5. **Edit.** Fix anything the AI got wrong: ingredients, steps, title.

### v2 (after the MVP works)
- **Shopping list.** Add the ingredients from several recipes, and the app merges duplicates ("2 onions + 1 onion = 3 onions").
- **"What can I cook?"** Enter what you have, and the app ranks saved recipes by how many ingredients match.
- **Unit conversion** between metric and US measures.
- Cloud backup and sync.

---

## 2. The hard part: getting the recipe out of a social link

Each platform behaves differently:

| Platform | Where the recipe usually is | How to get it |
|---|---|---|
| YouTube (videos and Shorts) | Description, sometimes only spoken | `yt-dlp` metadata (description), then subtitles or auto-captions |
| TikTok | Caption, often only spoken | `yt-dlp` metadata (caption), then the audio for transcription |
| Instagram Reels/posts | Caption, often "recipe in caption" | `yt-dlp` metadata (caption), with the page's `og:description` as a fallback, then audio |

**Pipeline** (runs on a small backend, not on the phone):
1. **Normalize the URL**: expand short links (`vm.tiktok.com`, `youtu.be`, `instagram.com/reel/...`) and strip tracking parameters.
2. **Fetch metadata** with `yt-dlp --dump-json --skip-download` to get the title, description or caption, thumbnail and uploader.
3. **Ask the AI whether the text contains a full recipe.**
   - If it does, extract the recipe.
   - If it doesn't (the caption only says "full recipe in video 👀"), go to step 4.
4. **Use what's said in the video.**
   - Use the subtitles if they exist (YouTube).
   - Otherwise, download only the audio with `yt-dlp -x` and transcribe it with Whisper (e.g. `faster-whisper` on the server, or a hosted speech-to-text API).
5. **Extract structured data.** Send caption (and, if needed, the video itself) to Gemini with a strict JSON schema (§4) and get the recipe JSON back.
6. **Return the result to the app.** If a result is unsure, flag it (e.g. "quantities estimated from video"). Then cache the result by URL.

**Why a backend and not phone-only:**
- `yt-dlp` and Whisper don't run well on Android.
- The AI API key must not ship inside the APK.
- Scraper fixes can go out without an app update.

**Risk:**
- Instagram and TikTok change often and sometimes block scrapers. Keep `yt-dlp` updated. You may need cookies from a burner account for Instagram.
- Always keep **manual edit / paste caption** as a fallback, so the app never dead-ends.

---

## 3. Tech stack

**Android app**
- Kotlin + Jetpack Compose (Material 3)
- Architecture: MVVM, with ViewModel + StateFlow
- Navigation Compose
- **Room** (SQLite) for recipes, ingredients, categories and the shopping list
- Retrofit/OkHttp + kotlinx.serialization to call the backend
- Coil for thumbnails
- Hilt for dependency injection (optional; manual DI is fine for v1)
- Min SDK 26, target the latest SDK

**Backend**
- Python + FastAPI, one main endpoint
- `yt-dlp`, ffmpeg, the Google Gen AI Python SDK (`google-genai`)
- AI model: `gemini-2.5-flash` (free tier). It is multimodal, so it watches the video directly instead of needing a separate speech-to-text step
- Cache: SQLite or Redis, keyed by normalized URL
- Deploy with Docker on Fly.io, Railway or a small VPS (ffmpeg is required)
- Simple auth: an app API token in the header, plus rate limiting

---

## 4. Data contracts

### Backend API
```
POST /extract
{ "url": "https://www.tiktok.com/@x/video/123" }

200 →
{
  "source": { "platform": "tiktok", "url": "...", "author": "@x", "thumbnail": "https://..." },
  "title": "Creamy Garlic Pasta",
  "servings": 2,
  "prep_minutes": 10,
  "cook_minutes": 15,
  "ingredients": [
    { "section": "Pasta", "quantity": 200, "unit": "g", "name": "spaghetti", "note": null },
    { "section": "Sauce", "quantity": 3, "unit": "clove", "name": "garlic", "note": "minced" },
    { "section": "Sauce", "quantity": null, "unit": null, "name": "salt", "note": "to taste" }
  ],
  "steps": ["Boil pasta...", "Fry garlic..."],
  "confidence": "high | medium | low",
  "warnings": ["Quantities estimated from spoken audio"]
}
```
- `quantity` is a number, or `null` for "to taste". This is what makes the scaler work.
- Use Gemini **structured output** (`response_schema`) with this schema so the JSON is always valid.

### Room entities (on device)
- `Recipe(id, title, servings, prepMin, cookMin, sourceUrl, platform, author, thumbnailUrl, steps: List<String>, createdAt, notes)`
- `Ingredient(id, recipeId, position, section, quantity: Double?, unit, name, note)`
- `Category(id, name, emoji, sortOrder)`
- `RecipeCategoryCrossRef(recipeId, categoryId)` (many-to-many)
- v2: `ShoppingItem(id, name, quantity, unit, checked, fromRecipeIds)`

---

## 5. Android project structure
```
app/src/main/
  AndroidManifest.xml          # share-target intent filter
  java/com/sabri/recipes/
    MainActivity.kt            # handles ACTION_SEND + navigation host
    data/
      db/ AppDatabase.kt, RecipeDao.kt, CategoryDao.kt, entities/
      remote/ ExtractApi.kt, dto/
      RecipeRepository.kt
    domain/
      IngredientScaler.kt      # quantity × (newServings / servings), nice fractions
      UrlParser.kt             # find + validate a URL inside shared text
    ui/
      home/        HomeScreen.kt (library grid, category chips, search)
      add/         AddRecipeScreen.kt (paste field, loading, error + retry)
      recipe/      RecipeDetailScreen.kt (Ingredients tab first, Steps tab)
      edit/        EditRecipeScreen.kt
      categories/  CategoriesScreen.kt
      theme/
backend/
  main.py  extractor.py  transcribe.py  llm.py  Dockerfile
```

**Share-sheet entry** (`AndroidManifest.xml`, on `MainActivity`):
```xml
<intent-filter>
  <action android:name="android.intent.action.SEND" />
  <category android:name="android.intent.category.DEFAULT" />
  <data android:mimeType="text/plain" />
</intent-filter>
```
- Read `intent.getStringExtra(Intent.EXTRA_TEXT)`. Instagram and TikTok put extra text around the link, so pull the URL out with a regex in `UrlParser`.
- Handle `onNewIntent` too, so sharing still works while the app is already open.
- Show a small "Extracting recipe…" sheet, then open the result.

---

## 6. Screens
1. **Home (library):** recipe cards with a thumbnail, category filter chips at the top, a search bar, and an "+ Add" button.
2. **Add / Extracting:** a paste field, a progress state ("Reading caption… Listening to video…"), and an error with **Retry** or **Enter manually**.
3. **Recipe detail:**
   - Header with the thumbnail, title, time and source link ("Open in TikTok").
   - **Ingredients tab (default):** servings stepper, checklist, and section headers. Buttons for "Copy list" and (v2) "Add to shopping list".
   - **Steps tab:** numbered steps, with the screen kept awake while cooking.
   - Save button, plus a picker for categories.
4. **Edit recipe:** editable ingredient rows (qty / unit / name), reorder, and add/remove.
5. **Categories:** create, rename, delete and reorder categories.
6. **v2: Shopping list:** merged items grouped by aisle, with checkboxes.

---

## 7. Build order (milestones)
1. **Backend v0:** a FastAPI `/extract` endpoint that uses yt-dlp metadata and AI extraction (caption only). Test with curl on 10 real links per platform.
2. **Android skeleton:** a Compose project, the share intent, a paste screen, a call to the backend, and the raw result on screen.
3. **Room + save:** entities and DAOs, the library screen, and the detail screen with the ingredients checklist.
4. **Ingredients polish:** servings scaler, sections, copy/share list, and the edit screen.
5. **Categories:** CRUD, many-to-many assignment, filter chips, and search.
6. **Backend v1:** transcript fallback (subtitles, then Whisper), caching, an auth token, and a Docker deploy.
7. **v2:** shopping list with ingredient merging, then "what can I cook", then sync.

---

## 8. Verification
- **Backend**
  - Keep a fixture list of about 30 real links: YouTube, Shorts, TikTok, Reels; with the recipe in the caption, and with it only spoken.
  - Run `/extract` on all of them and check that every response passes schema validation.
  - Track the share that have correct ingredients.
- **Unit tests**
  - `IngredientScaler`: 2→4 servings, fractions like ½ and ⅓, and `null` quantities left alone.
  - `UrlParser`: real share texts copied from each app.
  - DAO tests on an in-memory Room database.
- **On-device end-to-end**
  - Install with `./gradlew installDebug`.
  - Open TikTok, Instagram and YouTube, tap Share, and pick the app.
  - Confirm the recipe appears, and save it to a category.
  - Scale the servings and confirm the quantities change.
  - Kill the app, reopen it, and confirm the recipe is still saved.
- **Failure paths:** private video, deleted post, a non-recipe video, and airplane mode. Each one should show a clear error and the manual-entry option.
