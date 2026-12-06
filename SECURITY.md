# Security

## Reporting a problem

If you find a security problem in CookinStash, please don't open a public issue. Report it privately
through GitHub instead: open the [Security tab](https://github.com/masam9/CookinStash/security) and
click **Report a vulnerability**.

I build CookinStash in my free time, so I can't promise a response time, but I read every report.

## What counts

- The app itself, for example how it stores or sends your Gemini API key, or a way to read another
  app's data.
- Problems in the code of this repo.

Problems in Google Gemini, yt-dlp or the platforms themselves (TikTok, Instagram, YouTube) belong to
those projects. Please report them there.

## Supported versions

Only the newest release gets fixes.

## How the API key is handled

The key is stored encrypted on the phone and is only ever sent to Google, in the `x-goog-api-key`
header. It's never logged, exported or included in backups.
