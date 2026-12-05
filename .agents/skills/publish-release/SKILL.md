---
name: publish-release
description: Use this skill when the user asks to publish a release.
---

# Publish Release

Write a changelog from the git log, then push a version tag; CI builds and publishes the release.

Building and uploading is done by `.github/workflows/release.yml`: pushing an `x.y.z-n` tag
(upstream version, dash, local build number, for example `3.3.4-1`; no `v` prefix) builds the signed
GitHub-flavor APKs, with `-n` appended to `versionName`, and creates a **draft** GitHub Release with
`rokkahub-<tag>-arm64-v8a.apk` and `mapping-<tag>.zip` attached. When the tag is `x.y.z-1` and the
nightly was last built from the tagged commit, the workflow publishes the nightly's files instead of
building, which takes a minute or two rather than about ten. Nothing is built or uploaded
locally, and nothing goes to Google Play: the fork has no Play listing.

Releases are published from `origin` (`jnaskali/rokkahub`); upstream (`rikkahub/rikkahub`) is only a
source of merges. Pass `-R jnaskali/rokkahub` to every `gh` command anyway, so the steps keep
working from a checkout that also has an upstream remote.

## Changelog

- Look at the commits since the previous release tag. Upstream changes arrive through merge commits
  titled `Merge upstream ...`; they are part of the changelog too.
- Summarize them as a changelog. Merge bug fixes and UI tweaks that belong together and keep the
  list at 10 entries or fewer.
- Avoid technical terms. One sentence per entry stating the feature or the problem; leave out the
  secondary behaviour and interaction details of a feature (things like "swipe between multiple
  images" or "show a hint when empty that links to the settings").
- English only, like everything else in the fork (see the fork policy in `AGENTS.md`).

Format:

```markdown
- xxx
- xxx
```

Once the changelog is written, ask the user to confirm it and wait for the confirmation.

## Steps

1. **Check the version**: read `versionName` and `versionCode` from `app/build.gradle.kts`. The
   tag is `<versionName>-<local build>`: the part before the dash is the upstream version and is
   not chosen here, the local build number after it is one more than the highest one already
   released for this upstream version, and `1` when there is none.
   ```bash
   git ls-remote --tags origin "refs/tags/<versionName>-*"
   ```
   `versionCode` must not be lower than the last release's, otherwise Android refuses to install
   the APK as an update; a new local build number alone is no reason to bump it. If it is too low,
   ask the user to bump it; do not change it on your own.
2. **Check the code is pushed**: the working tree is clean and HEAD is on `origin/master`
   (`git fetch origin`, then `git status` shows nothing ahead). A tag on an unpushed commit makes
   CI build something other than what the user believes was released.
3. **Write the changelog** and confirm it with the user.
4. **Tag and push**: pushing the tag triggers the build, so confirm with the user first.
   ```bash
   git tag <versionName>-<local build>
   git push origin <versionName>-<local build>
   ```
5. **Wait for CI**: find the run with `gh run list -R jnaskali/rokkahub --workflow release.yml`,
   then wait with `gh run watch <run-id> -R jnaskali/rokkahub --exit-status`.
   - On failure, read the cause with `gh run view <run-id> -R jnaskali/rokkahub --log-failed` and
     tell the user. After the fix, rerun with `gh run rerun <run-id> -R jnaskali/rokkahub --failed`;
     do not delete and re-push the tag.
   - A failed version check means the upstream part of the tag and `versionName` disagree; ask the
     user whether to delete and re-create the tag or to change the version.
6. **Write the changelog**: once the draft release carries the APK and the mapping zip, write the
   confirmed changelog into it:
   ```bash
   gh release edit <tag> -R jnaskali/rokkahub --notes-file <changelog-file>
   ```
7. **Publish**: after the user confirms, publish the draft:
   ```bash
   gh release edit <tag> -R jnaskali/rokkahub --draft=false --latest
   ```
