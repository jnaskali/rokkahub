# Customizations

This file records every difference between this fork and upstream so the delta is always visible at a glance. The rules for making downstream changes are in [Fork Policy (Rokka)](AGENTS.md#fork-policy-rokka); the detailed list lives here, outside the upstream-owned `AGENTS.md`, so merges with upstream stay trivial.

Keep this list up to date whenever the fork diverges from upstream.

- **Docs**: `README.md` rewritten in English for the fork, with quick title-level listing of changes and less bloat.
- **Branding**: the app is called `RokkaHub` (`app_name` in every locale, the About page title and the
  README heading), the About page shows "a RikkaHub fork by Juhani Naskali" as a subtext under the
  title, and it uses the application ID `fi.naskali.rokkahub`; the `namespace` and Kotlin packages
  stay `me.rerere.rikkahub` so merges with upstream are unaffected. Launcher, themed
  (monochrome) and notification icons, as well as `docs/icon.png`, are generated from
  `docs/rokkahub-icon.webp`.
- **No tracking or telemetry**: Firebase Analytics and Crashlytics are gone (Gradle plugins, BOM,
  the event logging in `ChatVM`, and the `GOOGLE_SERVICES_JSON` step in both workflows), so the
  app builds without `google-services.json`. The on-device `CrashHandler` and the in-app Request
  Logs page are untouched.
- **No phone-home**: the update checker (`updates.rikka-ai.com`) is removed together with the
  drawer's update card and the "pause for N days" reminder setting, as are `SponsorAPI`
  (`sponsors.rikka-ai.com`), the donate page with its reminder dialog, and the unused
  `api.rikka-ai.com` Retrofit. Only the SemVer comparator survives as `utils/Version.kt`.
- **No sponsor or affiliate content**: sponsor/reseller presets are dropped from
  `DEFAULT_PROVIDERS`, `RecommendedProviders.kt` and the "Recommended providers" sheet are deleted,
  and the hard-coded AiHubMix `APP-Code` and OpenRouter `X-Title`/`HTTP-Referer` headers are gone
  from `ai` and `mediagen`. The default TTS preset is OpenAI instead of AiHubMix and the SiliconFlow
  preset no longer links to a referral URL. Providers that users already configured are kept.
- **OpenRouter attribution is a setting** (downstream): `NetworkSetting.openRouterAppTitle` /
  `openRouterAppUrl` (defaults `RikkaHub` / `https://rikka-ai.com`) are applied to `openrouter.ai`
  requests only by `data/remote/OpenRouterAttributionInterceptor.kt` and edited under Settings →
  Network by `OpenRouterIdentityGroup.kt`. A blank value sends no header; a provider's custom
  header wins.
- **No upstream promotion**: QQ/Discord/documentation links, the `rikka-ai.com` watermarks on
  exported images (`ConversationExport`, `Mermaid`), `.github/FUNDING.yml` and the AiHubMix
  "10% off" tag are removed. The About page, the share text and the web UI footer point to
  `https://jnaskali.github.io/rokkahub/` and `https://github.com/jnaskali/rokkahub`.
- **Release logging**: the OkHttp `HttpLoggingInterceptor` (headers to logcat) only runs in debug
  builds.
- **Versioning**: releases are tagged `<upstream version>-<local build>` (`3.3.4-1`, `3.3.4-2`,
  ...) instead of upstream's bare `x.y.z`. At the end of `defaultConfig` in
  `app/build.gradle.kts` the fork first exposes upstream's bare `versionName` as
  `BuildConfig.UPSTREAM_VERSION_NAME` and then appends the local build number to `versionName`, so
  the APK and the About page report the same string as the tag, while the default User-Agent
  (`DataSourceModule.kt`, `SettingPreferencesNetworkPage.kt`) stays upstream's
  `RikkaHub-Android/<upstream version>` without the local build number. The number comes from the
  `rokkaLocalBuild` Gradle property and defaults to `1`; `versionCode` stays upstream's, so Android
  still installs every later build as an update.
- **CI workflows** (`.github/workflows/`): `release.yml` and `daily-build.yml` are rewritten in
  English and trimmed to what the fork publishes. The Play AAB build and the Google Play upload are
  gone (the fork has no Play listing; the `play` flavor stays in Gradle), the `KEY_BASE64` /
  `SIGNING_CONFIG` secrets are validated up front instead of failing on an unsigned APK, artifacts are
  named `rokkahub-<version>-arm64-v8a.apk`, and each workflow has a `concurrency` group and a timeout.
  `release.yml` runs on `x.y.z-n` tags and builds with `-ProkkaLocalBuild=n`; for an `x.y.z-1` tag on
  the commit the nightly was last built from it publishes the nightly's arm64 APK and mapping
  instead of building again. The daily build skips a scheduled run when the nightly is already a
  build of `master` HEAD. It merges
  new commits from upstream `master` into `master` before building and pushes the merge only after
  the APK builds, so a conflicting merge just fails the run. The `publish-release` skill
  (`.agents/skills/publish-release/SKILL.md`) targets `jnaskali/rokkahub` with English-only
  changelogs and no Play steps.
- **Kept on purpose**: the "RikkaHub" hosted search provider (needs an upstream API key), the
  models.dev catalog refresh, the `rikkahub.github.io` MCP OAuth client metadata URL and the
  default `RikkaHub-Android/<version>` User-Agent.
- **SillyTavern Multiple Greetings** (downstream feature): the card importers read `alternate_greetings`
  into `Assistant.alternateGreetings` (`data/model/Assistant.kt`), and a new conversation opens on
  the first preset message with the greetings as branches of that node
  (`data/model/AssistantPresetMessages.kt`, wired in `ChatService.newConversation`), so they switch
  like regenerated replies. The greetings are edited, reordered and added on the prompt page by
  `AlternateGreetingsSection` (`ui/pages/assistant/detail/AssistantAlternateGreetings.kt`).
  `TavernCardFields.kt` (same package) also folds the card's example dialogue and post-history/depth
  instructions into the system prompt, and `AssistantImporter.kt` accepts V1 cards (flat JSON without
  a `spec`, detected by shape) and uses the card image as the assistant's avatar.
- **Token cost** (downstream feature): `Model.inputPrice` / `cachedInputPrice` / `outputPrice` are an
  optional price in USD per 1M tokens, edited under the model's context length by
  `ModelTokenPriceEditor` (`ui/pages/setting/`). `data/ai/TokenCost.kt` turns a `TokenUsage` into a
  cost (cached tokens use the input price unless a cached price is set) and formats it. With
  `DisplaySetting.showTokenCost` (Settings → UI, "Show Token Cost") on, `ChatMessageNerdLine`
  shows the cost of the whole response after the context stats, and the date headers of the chat
  drawer (`ChatDrawerVM.dailyTokenCosts`, backed by the read-only `TokenCostDAO` on
  `usage_record`) show the day's total for the current assistant's requests (chat replies, context
  compression and title generation, i.e. the usage records carrying the assistant ID). Nothing is
  shown for models without both an input and an output price.
- **Automatic token prices** (downstream feature): `data/remote/TokenPriceFetcher.kt` reads prices
  from the model list of providers whose base URL is on `openrouter.ai`, `nano-gpt.com` or
  `tensorx.ai` (per-token on OpenRouter, per-1M elsewhere, cached price included).
  `AutoTokenPriceUpdate` (`ui/pages/setting/`) runs on the provider page: models without a price
  are filled in silently, and models whose saved price differs from the provider's are listed in a
  dialog ("Overwrite all" / "Keep current"). "Keep current" sets `Model.pricesPinned`, after which
  the model is neither updated nor asked about again.
- **Italic and strikethrough colors** (downstream feature): `DisplaySetting.emphasizeItalicText` and
  `redStrikethroughText` (both default off, under Settings → UI below "Highlight Quoted Text"; the
  switches read "Emphasize Italic Text" and "Red Strikethrough Text") color
  `*italic*` and `~~strikethrough~~` text in every `MarkdownBlock` (chat messages, reasoning, tool
  details and the settings preview). BetterText's `MarkdownTheme` has no style slots for these, so
  `ui/components/richtext/MarkdownInlineTint.kt` recolors the parsed `MarkdownDocument` by merging a
  hard-coded color into the parser's `MarkdownInline.Styled` spans: italic is the lighter gray `#6F6F74` on light and
  the darker gray `#8A8A8E` on dark themes, strikethrough is `#B3261E`. `MaterialMarkdown` gets an `inlineTint`
  parameter for it; when it is null the string-based rendering path is unchanged. The floating chat
  window uses the plain `MaterialMarkdown` and is not tinted.
- **Lorebook AutoSuggest** (downstream feature): the wand button in the Edit Lorebook sheet
  (`ui/pages/extensions/PromptPage.kt`, left of the add-entry button) saves the sheet and opens
  `LorebookUpdatePage` (`ui/pages/extensions/LorebookUpdatePage.kt`) for that lorebook. The page picks a chat
  (all chats, latest updated first) and a model (remembered in `Settings.lorebookUpdateModelId`, defaulting to the
  chat's model) and sends the chat history plus the current entries to the model through `LorebookUpdater`
  (`data/ai/LorebookUpdater.kt`); usage is recorded under the new `UsageSource.LOREBOOK`. Both directions use the
  same XML shape (`<entry>` with `<title>`, `<keys>`, `<content>`). Updates are listed before new entries and have a word-level diff view
  (`LorebookEntryDiff.kt`: additions in green, removals struck through). The system prompt is edited in a sheet with
  a Save button and stored in `Settings.lorebookUpdatePrompt` (default in `data/ai/prompts/LorebookUpdatePrompt.kt`); a fixed
  format contract is always appended. Suggestions are matched to existing entries by normalized title: an update
  replaces the content and takes the merged keyword list, a new title is appended, and the AI never deletes or
  renames entries. Importing hands the drafts to the edit sheet through `LorebookUpdateHandoff`, where they open
  as an unsaved draft ("Import all" also closes the page); nothing is saved until Confirm. The toast asking to confirm or
  cancel is shown when the edit sheet reopens, not on each import.
- **"Manage" lorebooks opens the Lorebooks tab** (downstream fix): `Screen.Prompts` carries a `lorebooks` flag
  (`RouteActivity.kt`, `PromptPage(openLorebooks)`). The Manage button and the empty-state button of the lorebook
  list in the chat's extension sheet (`ExtensionSelector.kt`) and on the assistant's Extensions page
  (`AssistantExtensionsPage.kt`) set it; every other entry point still opens the first tab.
- **Titles and suggestions follow the conversation's language** (downstream fix): the default title prompt
  (`prompts/TitleSummary.kt`), the default suggestion prompt (`prompts/Suggestion.kt`) and the default assistant
  system prompt (`DefaultSettings.kt`) no longer tell the model to answer in a fixed language, which was the
  device locale filled into `{locale}`. A chat in English on a Finnish phone used to get Finnish titles, and
  memory consolidation, which reads those titles, followed along. `{locale}` itself is unchanged and still
  expands to the device locale wherever a prompt uses it; these three defaults simply stopped using it.
- **Delete and reset memory** (downstream feature): a destructive row at the bottom of Manage Memory
  (`AssistantMemoryPage.kt`, `AssistantDetailVM.resetMemory()`) deletes every file of the memory store and rewinds
  the per-conversation progress kept in `memory_consolidation`, so the next manual Dream reads every chat of the
  store's assistants from its first turn. It never starts a run: `MemoryConsolidationScheduler.reset()` only
  cancels the idle timer and forgets the pending list. The two pending lookups in `MemoryConsolidationDAO` no
  longer apply the seven-day window to conversations whose progress was rewound, so the backlog keeps draining
  across runs and app restarts. Forked conversations, normally skipped so their copied history is not counted
  twice, are read again after a reset.
- **Workflows** (downstream feature): a workflow runs a prompt for an assistant when its trigger fires, in a new
  conversation of that assistant. Model in `data/model/Workflow.kt`: `Workflow` (name, prompt, optional `chatModelId`
  that overrides the assistant's model for this workflow, trigger, `enabled`,
  `skipIfLate`, `lastRunAt`) is stored in `Assistant.workflows` (no new DataStore key); `WorkflowTrigger` is a sealed
  class with `Scheduled` (time plus ISO weekdays, none selected means daily), `Interval` (minutes, 15 minimum),
  `Monthly` (clamped to the last day of short months), `Once` (disabled after it ran) and `Geofence` (a `Place` id
  plus enter or exit). `Place` (name, coordinates, radius) lives in `Settings.places`, a new key in
  `PreferencesStore`/`SettingsFields`. Schedule math is `service/workflow/WorkflowSchedule.kt` (unit tested).
  Scheduling uses WorkManager, which is a declared dependency that upstream doesn't use: one non-expedited
  one-time job per time-based workflow, delayed to its next occurrence and replaced whenever the settings change
  (`WorkflowScheduler.kt`); jobs survive reboots on their own. Geofences use `LocationManager.addProximityAlert`,
  one alert per referenced place, registered by `GeofenceRegistrar.kt` and re-registered after a reboot by
  `WorkflowBootReceiver` (new `RECEIVE_BOOT_COMPLETED`, fine/coarse and background location permissions; the
  background grant is asked for on the Places page). `GeofenceReceiver` queues a job per matching workflow, and
  `WorkflowManager` runs them with a 10-minute cooldown per workflow and the optional skip-if-more-than-an-hour-late
  rule and plays the app's `bingbingbing` sound effect when a triggered run finishes (not for "Run now").
  `WorkflowWorker` holds a dataSync foreground notification while it runs; the manifest merges
  `SystemForegroundService` with that type. The only change in upstream logic is `ChatService.runWorkflow()`, which
  starts a conversation bound to an explicit assistant without switching the selected one. UI: "Workflows" under
  Settings → Models & Services (`SettingWorkflowsPage.kt`, assistants without workflows are hidden, "Places" entry
  on top), a "Workflows" row on the assistant page (`AssistantWorkflowsPage.kt`), the editor
  (`AssistantWorkflowDetailPage.kt`) and the place pages; routes `Screen.SettingWorkflows`, `SettingPlaces`,
  `SettingPlaceDetail`, `AssistantWorkflows` and `AssistantWorkflowDetail` in `RouteActivity.kt`. Tools that need
  approval can't be answered during a run. Runs are approximate by design; strings are English only.
