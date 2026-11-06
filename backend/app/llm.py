"""Recipe extraction with Gemini (structured JSON output, optional video input)."""

import os
import time
from dataclasses import dataclass
from pathlib import Path

from google import genai
from google.genai import errors, types

from .fetch import SourceContent
from .schemas import ExtractedRecipe

MODEL = os.getenv("GEMINI_MODEL", "gemini-2.5-flash")

SYSTEM = """You extract cooking recipes from social media posts (captions, video descriptions, and the video itself when provided).

Rules:
- Ingredients are the most important output. List every ingredient mentioned, written on screen,
  or spoken in the video, in order of use.
- Split each ingredient into quantity (number), unit, name and note. Convert fractions and
  unicode fractions to decimals (½ -> 0.5, 1 1/2 -> 1.5). Ranges like "2-3" use the lower number
  and put "2-3" in the note.
- Never invent quantities. If an amount isn't stated or shown, use null. If you estimated an
  amount from what is visible in the video, add a warning saying so.
- If ingredients are grouped (e.g. "For the sauce:"), put the group name in `section`.
- Steps: short, imperative, one action per step.
- Ignore hashtags, promo codes, links, "follow for more" and other non-recipe text.
- Keep the post's language; don't translate.
- If there is no actual recipe (e.g. the caption only says "recipe in the video" and no video
  is given), set is_recipe=false, return empty lists and confidence "low"."""


class LLMError(Exception):
    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code


@dataclass(frozen=True)
class GeminiConfig:
    """Per-request Gemini settings. Empty values fall back to the server's .env."""

    api_key: str | None = None
    model: str | None = None

    @property
    def model_name(self) -> str:
        return (self.model or "").strip() or MODEL


_clients: dict[str | None, genai.Client] = {}


def client(cfg: GeminiConfig) -> genai.Client:
    key = (cfg.api_key or "").strip() or None
    if key not in _clients:
        if key is None and not (os.getenv("GEMINI_API_KEY") or os.getenv("GOOGLE_API_KEY")):
            raise LLMError("no_api_key", "No Gemini API key. Add one in the app (Settings → Gemini API key) "
                                         "or set GEMINI_API_KEY in backend/.env.")
        if len(_clients) > 16:  # keys typed in the app; don't grow forever
            _clients.clear()
        _clients[key] = genai.Client(api_key=key) if key else genai.Client()
    return _clients[key]


def _context_text(src: SourceContent) -> str:
    parts = [f"Platform: {src.platform}"]
    if src.author:
        parts.append(f"Author: {src.author}")
    if src.title:
        parts.append(f"Title: {src.title}")
    parts.append(f"Caption / description:\n{src.description or '(empty)'}")
    return "\n\n".join(parts)


def _generate(cfg: GeminiConfig, contents: list) -> ExtractedRecipe:
    try:
        resp = client(cfg).models.generate_content(
            model=cfg.model_name,
            contents=contents,
            config=types.GenerateContentConfig(
                system_instruction=SYSTEM,
                response_mime_type="application/json",
                response_schema=ExtractedRecipe,
            ),
        )
    except errors.ClientError as e:
        if e.code == 429:
            raise LLMError("busy", "AI rate limit reached (free tier). Wait a minute and try again.") from e
        if e.code in (401, 403) or "API key" in (e.message or ""):
            raise LLMError("bad_api_key", "The Gemini API key was rejected.") from e
        if e.code == 404:
            raise LLMError("bad_model", f"Gemini model \"{cfg.model_name}\" wasn't found. "
                                        "Pick another model in Settings.") from e
        raise LLMError("llm_error", f"AI request failed ({e.code}): {e.message}") from e
    except errors.ServerError as e:
        raise LLMError("llm_error", f"AI service error ({e.code}). Try again.") from e

    parsed = resp.parsed
    if isinstance(parsed, ExtractedRecipe):
        return parsed
    if resp.text:
        return ExtractedRecipe.model_validate_json(resp.text)
    raise LLMError("llm_error", "The AI returned no result (possibly blocked by safety filters).")


def extract_from_text(cfg: GeminiConfig, src: SourceContent) -> ExtractedRecipe:
    """Cheap first pass: caption/description only."""
    return _generate(cfg, [_context_text(src)])


def extract_from_youtube(cfg: GeminiConfig, src: SourceContent) -> ExtractedRecipe:
    """Gemini can watch public YouTube videos directly from the URL."""
    video = types.Part(file_data=types.FileData(file_uri=src.url))
    return _generate(cfg, [video, _context_text(src)])


def extract_from_video_file(cfg: GeminiConfig, src: SourceContent, path: Path) -> ExtractedRecipe:
    """Upload a downloaded video (TikTok/Instagram), wait for processing, extract, then delete it."""
    c = client(cfg)
    f = c.files.upload(file=path)
    try:
        deadline = time.monotonic() + 120
        while f.state == types.FileState.PROCESSING:
            if time.monotonic() > deadline:
                raise LLMError("llm_error", "Video processing took too long.")
            time.sleep(2)
            f = c.files.get(name=f.name)
        if f.state == types.FileState.FAILED:
            raise LLMError("llm_error", "The AI couldn't process this video.")
        return _generate(cfg, [f, _context_text(src)])
    finally:
        try:
            c.files.delete(name=f.name)
        except Exception:
            pass
