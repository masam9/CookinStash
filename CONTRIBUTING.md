# Contributing to CookinStash

Thanks for wanting to help! CookinStash is a small project that I build in my free time, so here's
how to make it easy for both of us.

## Bugs, questions and ideas

- **Found a bug?** Open an [issue](https://github.com/masam9/CookinStash/issues/new/choose) with the bug form.
- **Have a question or an idea?** Post it in [Discussions](https://github.com/masam9/CookinStash/discussions).
- **Found a security problem?** Please don't post it publicly. See [SECURITY.md](SECURITY.md).

Never post your Gemini API key. Check screenshots and logs before you share them.

## Before you write code

I decide what goes into the app, so please open an issue or a discussion first and wait until we've
agreed on it. That way you don't spend time on something I can't merge.

## Building the app

[docs/SETUP.md](docs/SETUP.md) takes you from a fresh computer to the app running on your phone.

## Making a pull request

1. Make one branch per change from the latest `main`, named `fix/…`, `feature/…`, `docs/…` or `chore/…`.
2. Keep the pull request small and about one thing. Write `Closes #N` if it closes an issue.
3. From `android/`, run `./gradlew testDebugUnitTest assembleRelease`. It has to pass.
4. If people who use the app will notice the change, add one line under `## [Unreleased]` in
   [CHANGELOG.md](CHANGELOG.md), in plain words. Don't change the version number; I do that when I
   release.
5. For changes you can see, add screenshots in light and dark mode.

## Design rules

- Colors only from `MaterialTheme.colorScheme`, never hex values in screens. It has to work in all
  nine colors, in light and dark.
- Text styles and shapes only from `ui/theme/Theme.kt`.
- Motion follows [docs/design/MOTION.md](docs/design/MOTION.md) and uses the tokens in `ui/theme/Motion.kt`.
- Touch targets are at least 48 dp, icon-only buttons have a `contentDescription`, nothing is shown
  by color alone, and it works with the largest font size.

## Never

- Commit API keys, keystores or passwords.
- Log, export or back up the Gemini API key.
- Change the app ID, the database file name or the names of stored settings.
- Change the database schema without a migration.
- Add a server, analytics or accounts.

## AI tools

I build CookinStash with the help of AI coding tools, and you're welcome to use them too. Just test
your change on a real phone and make sure you can explain every line.

## License

CookinStash is licensed under GPL-3.0. By sending a pull request, you agree that your contribution
is licensed under it too.

I review everything myself, so replies can take a while. Thanks for your patience!
