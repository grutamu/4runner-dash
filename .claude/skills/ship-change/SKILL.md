---
name: ship-change
description: How to get a change to the 4Runner dash app onto the truck's radio - branch, pull request, automatic tests, merge, and the release the radio downloads. Use for any change to this repo that should be committed, pushed, merged, released, deployed or installed, and when a build or release fails or the radio does not see an update.
---

# Ship a change

`main` is what the truck runs. Merging to it is the deployment: GitHub tests, signs and publishes the app, and the
radio downloads it. Never push to `main`; GitHub refuses it. No computer needs the signing key.

    branch -> pull request -> "test" passes -> squash merge -> release v0.6.N -> radio offers it

## Steps

1. Start from the latest main: `git fetch origin && git switch -c short-name origin/main`.
   If another agent may be working in this checkout, use a separate `git worktree`.
2. Make the change. Add or update checks: `app/test/logic/` for rules, `app/test/checks.js` and `mock.js` for screens.
   A new bridge method in `MainActivity.java` needs a stand-in in `mock.js`.
3. Test here if the tools are installed; otherwise the pull request does it.
   - `app/build.sh && app/test/logic.sh && app/test/run.sh`, then look at the pictures in `app/build/shots`.
   - On Linux set `ANDROID_HOME`, and `CHROME=google-chrome`.
   - For anything drawn over other apps, reverse, or updates: `app/test/device/run.sh <emulator>`.
4. Commit, `git push -u origin HEAD`, and open the pull request with `gh pr create`.
   **The title is shown on the truck's screen as what's new**, so write it for the driver: "Show oil temperature on Home".
   In the body say what was tested and what still needs checking in the truck.
5. Wait for the `test` check. If it fails, read it with `gh run view <id> --log-failed`, fix, and push again.
6. Merge only if the user asked for this change to be merged, shipped or released. Otherwise give them the link and stop.
   `gh pr merge --squash --delete-branch`
7. After merging, find the run with `gh run list --branch main --limit 1`, wait for it, and confirm with `gh release view`.
   Tell the user the version number.

## Rules

- This repo is public. No addresses, location, VIN, phone numbers, keys, `probe-output/`, or files copied off the radio.
- Nothing may cover the backup camera. Read "Reverse" in `docs/features.md` before touching overlays or opening screens.
- Do not install on the radio or claim something works in the truck unless it was tried there.
- Do not change the signing key, the `EXPECTED` fingerprint, or the package name. Android would refuse every later update,
  and the only way out is uninstalling, which erases trips and settings.
- Be very careful with `Updater.java`, `App.java` and the start of `Engine.java`. If a release crashes on start or cannot
  update, the truck cannot fetch the fix and someone has to install it by cable or ADB.

## Versions

`app/AndroidManifest.xml` holds `0.6`; `build.sh` adds the number of commits, giving `0.6.14`. Do not add a `versionCode`.
Raise `0.6` to `0.7` for a set of new features. Merges that only touch docs or tests make no release.

## Undoing a bad release

Android does not go back to a lower version. Revert the pull request (`gh pr revert <number>`) and merge the revert, which makes a
new, higher release. If it is dangerous, first run `gh release delete v0.6.N` so radios that have not fetched it never do.

## The radio does not see an update

It checks 30 seconds after starting, every 6 hours, and with **Settings, Automatic updates, Check now**. It needs internet.
Check that `https://github.com/grutamu/4runner-dash/releases/latest/download/update.json` has a higher `code` than the radio.
Problems are in the radio's log under `"src":"update"`.
