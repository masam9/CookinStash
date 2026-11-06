"""Recipe extraction API.

POST /extract       {"url": "<shared text or link>"} -> RecipeResponse
POST /extract-text  {"text": "<pasted caption>"}     -> RecipeResponse

Optional headers from the app: X-Gemini-Key and X-Gemini-Model. When set they are used
instead of GEMINI_API_KEY / GEMINI_MODEL from .env.

Flow for /extract: read the caption (fast, cheap). If it has no full recipe, let Gemini
watch the video (YouTube by URL; TikTok/Instagram are downloaded and uploaded).
"""

import logging
import os
import secrets
import tempfile
from pathlib import Path

from dotenv import load_dotenv
from fastapi import Depends, FastAPI, Header, HTTPException
from fastapi.concurrency import run_in_threadpool

load_dotenv()

from . import llm  # noqa: E402
from .fetch import FetchError, SourceContent, download_video, fetch_source  # noqa: E402
from .schemas import ExtractedRecipe, ExtractRequest, ExtractTextRequest, RecipeResponse, Source  # noqa: E402

log = logging.getLogger("uvicorn.error")
app = FastAPI(title="Recipe Saver API")

APP_TOKEN = os.getenv("APP_TOKEN")  # shared secret the Android app sends; unset = no auth (dev)
_cache: dict[str, RecipeResponse] = {}


def check_token(x_app_token: str | None = Header(default=None)) -> None:
    if APP_TOKEN and not (x_app_token and secrets.compare_digest(x_app_token, APP_TOKEN)):
        raise HTTPException(status_code=401, detail="Invalid app token.")


def gemini_config(
    x_gemini_key: str | None = Header(default=None),
    x_gemini_model: str | None = Header(default=None),
) -> llm.GeminiConfig:
    return llm.GeminiConfig(api_key=x_gemini_key, model=x_gemini_model)


@app.get("/health")
def health() -> dict:
    return {"ok": True, "model": llm.MODEL}


def _http_error(e: llm.LLMError) -> HTTPException:
    status = 503 if e.code == "busy" else 502
    return HTTPException(status_code=status, detail={"code": e.code, "message": str(e)})


def _good_enough(r: ExtractedRecipe) -> bool:
    return r.is_recipe and len(r.ingredients) >= 2 and r.confidence != "low"


def _extract_from_video(cfg: llm.GeminiConfig, src: SourceContent) -> ExtractedRecipe:
    if src.platform == "youtube":
        return llm.extract_from_youtube(cfg, src)
    with tempfile.TemporaryDirectory(prefix="recipe-") as tmp:
        path = download_video(src.url, Path(tmp))
        return llm.extract_from_video_file(cfg, src, path)


@app.post("/extract-text", response_model=RecipeResponse, dependencies=[Depends(check_token)])
async def extract_text(req: ExtractTextRequest, cfg: llm.GeminiConfig = Depends(gemini_config)) -> RecipeResponse:
    """Fallback when the link can't be read: the user pastes the caption / recipe text."""
    src = SourceContent(platform="other", url="", title=None, description=req.text, author=None, thumbnail=None)
    try:
        recipe = await run_in_threadpool(llm.extract_from_text, cfg, src)
    except llm.LLMError as e:
        raise _http_error(e)
    if not recipe.is_recipe:
        raise HTTPException(status_code=422, detail={"code": "no_recipe_in_text", "message": "Couldn't find a recipe in that text."})
    return RecipeResponse(source=None, **recipe.model_dump(exclude={"is_recipe"}))


@app.post("/extract", response_model=RecipeResponse, dependencies=[Depends(check_token)])
async def extract(req: ExtractRequest, cfg: llm.GeminiConfig = Depends(gemini_config)) -> RecipeResponse:
    try:
        src = await run_in_threadpool(fetch_source, req.url)
    except FetchError as e:
        raise HTTPException(status_code=422, detail={"code": "fetch_failed", "message": str(e)})

    if src.url in _cache:
        return _cache[src.url]

    try:
        recipe = await run_in_threadpool(llm.extract_from_text, cfg, src)
        log.info("caption pass: is_recipe=%s ingredients=%d confidence=%s",
                 recipe.is_recipe, len(recipe.ingredients), recipe.confidence)
        if not _good_enough(recipe):
            log.info("caption not enough, watching the video (%s)", src.platform)
            try:
                recipe = await run_in_threadpool(_extract_from_video, cfg, src)
            except FetchError as e:
                log.warning("video download failed: %s", e)
                if not recipe.is_recipe:
                    raise HTTPException(status_code=422, detail={
                        "code": "no_recipe_in_text",
                        "message": "No recipe in the caption and the video couldn't be downloaded. "
                                   "You can paste the recipe text instead.",
                    })
    except llm.LLMError as e:
        raise _http_error(e)

    if not recipe.is_recipe:
        raise HTTPException(status_code=422, detail={
            "code": "no_recipe",
            "message": "Couldn't find a recipe in this post. You can paste the recipe text instead.",
        })

    result = RecipeResponse(
        source=Source(platform=src.platform, url=src.url, author=src.author, thumbnail=src.thumbnail),
        **recipe.model_dump(exclude={"is_recipe"}),
    )
    _cache[src.url] = result
    return result
