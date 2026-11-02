"""Turn a shared social link into text we can extract a recipe from."""

import re
from pathlib import Path
from dataclasses import dataclass, field
from typing import Optional
from urllib.parse import parse_qsl, urlencode, urlparse, urlunparse

import yt_dlp

URL_RE = re.compile(r"https?://[^\s<>\"']+")

# Query params that only track the share and never change the content.
TRACKING_PARAMS = {
    "igsh", "igshid", "si", "feature", "utm_source", "utm_medium", "utm_campaign",
    "is_from_webapp", "sender_device", "_r", "_t", "share_app_id", "share_link_id",
}


class FetchError(Exception):
    """The link could not be read (private, deleted, blocked, unsupported)."""


@dataclass
class SourceContent:
    platform: str
    url: str
    title: Optional[str]
    description: str
    author: Optional[str]
    thumbnail: Optional[str]
    subtitles: Optional[str] = None  # filled by the transcript fallback (milestone 6)
    extra: dict = field(default_factory=dict)


def find_url(text: str) -> Optional[str]:
    """Share texts from Instagram/TikTok wrap the link in other words; pull the URL out."""
    m = URL_RE.search(text)
    return m.group(0).rstrip(".,)") if m else None


def detect_platform(url: str) -> str:
    host = urlparse(url).netloc.lower()
    if "youtube.com" in host or "youtu.be" in host:
        return "youtube"
    if "tiktok.com" in host:
        return "tiktok"
    if "instagram.com" in host:
        return "instagram"
    return "other"


def clean_url(url: str) -> str:
    p = urlparse(url)
    query = [(k, v) for k, v in parse_qsl(p.query) if k not in TRACKING_PARAMS]
    return urlunparse(p._replace(query=urlencode(query), fragment=""))


def fetch_source(raw: str) -> SourceContent:
    url = find_url(raw)
    if not url:
        raise FetchError("No link found in the shared text.")
    url = clean_url(url)

    opts = {
        "quiet": True,
        "no_warnings": True,
        "skip_download": True,
        "noplaylist": True,
        "socket_timeout": 20,
    }
    try:
        with yt_dlp.YoutubeDL(opts) as ydl:
            info = ydl.extract_info(url, download=False)
    except yt_dlp.utils.DownloadError as e:
        raise FetchError(f"Couldn't read that post: {e.msg if hasattr(e, 'msg') else e}") from e

    if info.get("_type") == "playlist" and info.get("entries"):
        info = next(iter(info["entries"]))

    final_url = info.get("webpage_url") or url
    return SourceContent(
        platform=detect_platform(final_url),
        url=final_url,
        title=info.get("title"),
        description=info.get("description") or "",
        author=info.get("uploader") or info.get("channel") or info.get("uploader_id"),
        thumbnail=info.get("thumbnail"),
    )


def download_video(url: str, out_dir: Path, max_mb: int = 80) -> Path:
    """Download a small version of the video (for the AI to watch). Caller deletes out_dir."""
    opts = {
        "quiet": True,
        "no_warnings": True,
        "noplaylist": True,
        "socket_timeout": 20,
        # Prefer a single low-res file; otherwise merge separate video+audio with ffmpeg.
        "format": "best[height<=480][ext=mp4]/bv*[height<=480]+ba/best[height<=720]/bv*[height<=720]+ba/best/bv*+ba",
        "merge_output_format": "mp4",
        "noprogress": True,
        "max_filesize": max_mb * 1024 * 1024,
        "outtmpl": str(out_dir / "video.%(ext)s"),
    }
    try:
        with yt_dlp.YoutubeDL(opts) as ydl:
            ydl.extract_info(url, download=True)
    except yt_dlp.utils.DownloadError as e:
        raise FetchError(f"Couldn't download the video: {getattr(e, 'msg', e)}") from e
    files = [p for p in out_dir.iterdir() if p.is_file() and not p.name.endswith(".part")]
    if not files:
        raise FetchError("Couldn't download the video (too large or unavailable).")
    return files[0]
