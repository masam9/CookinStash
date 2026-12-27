# CookinStash

**Turn cooking videos from TikTok, Instagram and YouTube into real recipes, with the ingredients first.**

[![Latest release](https://img.shields.io/github/v/release/masam9/CookinStash?label=release)](https://github.com/masam9/CookinStash/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84)](https://github.com/masam9/CookinStash/releases/latest)
[![Obtainium](https://img.shields.io/badge/Obtainium-get%20it-6750A4)](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/masam9/CookinStash)
[![Ko-fi](https://img.shields.io/badge/Ko--fi-support-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/masam9)

[Download](https://github.com/masam9/CookinStash/releases/latest) · [Report a bug](https://github.com/masam9/CookinStash/issues) · [Support on Ko-fi](https://ko-fi.com/masam9)

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.jpg" width="23%" alt="My stash: the saved recipes with the category row">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.jpg" width="23%" alt="Reading a recipe from a video">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.jpg" width="23%" alt="A recipe with its ingredient checklist">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.jpg" width="23%" alt="Settings as a glass sheet in dark mode, with the 9 colors">
</p>

You found a great recipe in a video, but the ingredients are hidden in a long caption, flash by on
screen, or are only said out loud. Share the video to CookinStash and you get a clean recipe you can
actually cook from. It's saved in the app, so you can find it again later.

## What it does

- **Save a recipe in two taps.** In TikTok, Instagram or YouTube, tap *Share* and pick CookinStash. You can also paste a link.
- **Gets the recipe even when it's only in the video.** If the caption doesn't have it, the app watches the video and picks up what's said or shown.
- **Tick off ingredients** while you shop or cook.
- **Cooking for more or fewer people?** Change the number of servings and every amount changes with it.
- **Find recipes by name or by what's in them.** Search "chicken" and you see every recipe with chicken.
- **Sort recipes into your own categories**, like Breakfast or Dessert. One recipe can be in several.
- **Fix anything the app got wrong**, or write a recipe yourself.
- **Pick from 9 colors**, in light or dark mode.
- **Saved recipes work without internet.**

## What you need

- An Android phone with **Android 12 or newer**. It has to be a 64-bit phone, which almost every phone from the last few years is.
- A **Google account**, to get a free key for Google's AI (see Setup).

## Install

CookinStash isn't on Google Play. You install it from this page:

1. On your phone, open the [newest release](https://github.com/masam9/CookinStash/releases/latest).
2. Under *Assets*, tap the file that ends in **.apk** to download it.
3. Open the file. If Android asks, allow your browser to install apps. You only need to do this once.

**Updating:** download the newest file and install it the same way. Your recipes stay.

**Want updates by themselves?** Add CookinStash to [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/masam9/CookinStash). It installs the newest release from this page and tells you when there's a new one.

## Setup (once, about 2 minutes)

CookinStash uses Google's AI, called Gemini, to read the recipes. For that you need your own free
**API key**. Think of it as a password that lets the app use Gemini for you.

1. Open [aistudio.google.com/apikey](https://aistudio.google.com/apikey), sign in with your Google account and create a key. Copy it.
2. In CookinStash, open **Settings**, paste the key and tap **Save**. You can leave the model as it is.
3. Done. Share a cooking video to CookinStash.

## Your data

CookinStash has no account and no server of mine. But it isn't fully offline: to read a recipe, it
has to send things to other companies. Here is everything that leaves your phone.

**What gets sent, and to whom**

- **To TikTok, Instagram or YouTube:** the video's link, so the app can read the post and its picture. It's the same as opening the post in your browser. If a saved recipe's picture is missing later, the app asks for it again the same way.
- **To Google (Gemini):** the caption, with the post's title and the creator's name, and if needed the video, together with your key. Google also sees the recipe it sends back. What Google may do with all of this is set by [Google's Gemini terms](https://ai.google.dev/gemini-api/terms) and depends on where you live. With a free key, in some regions that includes Google using it to improve its AI and people at Google reading it.
- **Maybe to Google, through your phone's backup:** if your phone backs up app data to your Google account, your saved recipes and settings can be part of that backup. Your key is never included.
- **To GitHub, at most once a day and only on Wi-Fi (or another connection that isn't charged by data):** a check for updates of the part that reads the posts.

**What doesn't get sent**

- Nothing goes to me. There are no ads, no tracking and no analytics.
- To read a recipe, the app only sends that one post. Never your other recipes or anything else from your phone.
- Your key is stored encrypted on your phone and is only sent to Google.

**Backup**

- **Settings → Backup → Export recipes** saves your recipes, categories and pictures in one `.zip` file, at a place you pick, for example before you switch phones. *Import recipes* adds them again, and only the ones you don't have yet. Your Gemini key and your other settings are never in the file. The file has no password: anyone who gets it can read your recipes.

## Good to know

- **Instagram and TikTok sometimes block the app.** Then tap *Paste text* and paste the caption yourself.
- **Some TikTok and Instagram videos can't be read** because of how they're stored. You get a clear message and can use *Paste text*. This doesn't happen with YouTube.
- **Private posts** can't be read.
- **The AI can make mistakes.** Check the amounts before you cook. If the AI wasn't sure about something, the recipe shows a note.
- **The free key has a limit** on how many recipes you can read in a short time. If you hit it, wait a bit and try again.
- **It uses mobile data** for TikTok and Instagram videos: it starts downloading a small copy (at most 80 MB) right away, in case it has to watch the video, and deletes it right after.
- **On very slow internet,** a TikTok or Instagram video can take several minutes.

## Questions

**Does it cost anything?**
No. The app is free, and so is the Gemini key, within Google's limits.

**Why do I need my own key?**
There's no CookinStash server. Your phone talks to Google directly, so there's nobody in between, and
I don't need to charge anything to pay for a server.

**Will my recipes be lost when I update?**
No. Install the new version over the old one and everything stays.

## Support

CookinStash is free. If it saves you time, you can
[buy me a coffee on Ko-fi](https://ko-fi.com/masam9). It's completely voluntary and you don't get
anything extra, but it helps me keep working on the app.

## For developers

CookinStash is written in Kotlin with Jetpack Compose. [yt-dlp](https://github.com/yt-dlp/yt-dlp)
reads the post and Gemini turns it into a recipe. To build it yourself, see [docs/SETUP.md](docs/SETUP.md).

Found a bug? Open an [issue](https://github.com/masam9/CookinStash/issues/new/choose). Questions and ideas go to
[Discussions](https://github.com/masam9/CookinStash/discussions). Want to help with code? Read
[CONTRIBUTING.md](CONTRIBUTING.md) first. I decide what goes into the app, so please open an issue or
a discussion before you start on a pull request.

I build CookinStash myself with the help of AI coding tools. I plan, design, review and test every
change.

## Credits

- [yt-dlp](https://github.com/yt-dlp/yt-dlp) (Unlicense) reads the posts and downloads the videos.
- [youtubedl-android](https://github.com/JunkFood02/youtubedl-android) (GPL-3.0) runs yt-dlp on Android.
- [Fraunces](https://github.com/undercasetype/Fraunces) (SIL Open Font License 1.1, see [docs/licenses/OFL.txt](docs/licenses/OFL.txt)) is the font of the headings.

## Name and recipes

The name CookinStash and the egg icon are only for this app. If you publish your own version, please
give it a different name and icon.

Recipes and videos belong to their creators. CookinStash keeps a personal copy for your own cooking
and links back to the original post.

Not affiliated with TikTok, Instagram, YouTube or Google.
