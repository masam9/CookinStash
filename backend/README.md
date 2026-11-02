# Recipe Saver backend

Turns an Instagram / TikTok / YouTube link into a structured recipe (ingredients first) using Gemini.
If the caption has no recipe, Gemini watches the video (YouTube by URL, TikTok/Instagram downloaded + uploaded).

## Run locally
```bash
cd backend
python3 -m venv .venv && .venv/bin/pip install -r requirements.txt
cp .env.example .env   # add your GEMINI_API_KEY (free: https://aistudio.google.com/apikey)
.venv/bin/uvicorn app.main:app --reload --host 0.0.0.0 --port 8000
```

## Try it
```bash
curl -s localhost:8000/extract -H 'content-type: application/json' \
  -d '{"url":"https://www.youtube.com/shorts/XXXXXXXX"}' | python3 -m json.tool
```
`url` can also be the whole text the share sheet gives you; the link is pulled out.

## Errors (HTTP 422 / 502 / 503, `detail.code`)
- `fetch_failed`: private, deleted or blocked post
- `no_recipe_in_text` / `no_recipe`: no recipe in caption or video
- `no_api_key`, `bad_api_key`: fix GEMINI_API_KEY in .env
- `llm_error`, `busy` (free-tier rate limit): AI side problems

## Layout
- `app/fetch.py`: find + clean the URL, read caption/metadata with yt-dlp
- `app/llm.py`: Gemini structured output -> `ExtractedRecipe` (text, YouTube URL, or uploaded video)
- `app/schemas.py`: API contract (matches the Android app's DTOs)
- `app/main.py`: FastAPI app, token check, in-memory cache
