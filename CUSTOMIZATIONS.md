# Customizations

This file records every difference between this fork and upstream so the delta is always visible at a glance. The rules for making downstream changes are in [Fork Policy (Rokka)](AGENTS.md#fork-policy-rokka); the detailed list lives here, outside the upstream-owned `AGENTS.md`, so merges with upstream stay trivial.

Keep this list up to date whenever the fork diverges from upstream.

- **Docs**: `README.md` rewritten in English for the fork (fork intro, no downloads/sponsors/
  donations/notices/star history); upstream translations `README_ZH_CN.md` / `README_ZH_TW.md`
  and the sponsor/donation assets under `docs/` removed.
- **Branding**: the app is called `RokkaHub` (`app_name` in every locale, the About page title and the
  README heading), the About page shows "a RikkaHub fork by Juhani Naskali" as a subtext under the
  title, and it uses the application ID `fi.naskali.rokkahub`; the `namespace` and Kotlin packages
  stay `me.rerere.rikkahub` so merges with upstream are unaffected. Launcher, themed
  (monochrome) and notification icons, as well as `docs/icon.png`, are generated from
  `docs/rokkahub-icon.webp`.
- **SillyTavern Multiple Greetings** (first downstream feature, planned): import `first_mes` plus
  all `alternate_greetings` from character cards as alternative opening messages (branching on
  the first assistant message). Downstream logic lives in its own file next to
  `app/src/main/java/me/rerere/rikkahub/ui/pages/assistant/detail/AssistantImporter.kt`, with only
  minimal wiring inside upstream files.
