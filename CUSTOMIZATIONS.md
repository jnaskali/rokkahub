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
  The fork name is also used everywhere upstream shows "RikkaHub" to the user or to third parties:
  the Phone Use accessibility service (`phone_use_accessibility_label`, the Phone Use hints in every
  locale, and the messages `PhoneUseTool` gives the model, which quote the service name), the web
  server (mDNS service name `rokkahub`, so the address is `rokkahub.local`, plus its notification and
  setting strings), the quick start page, the Step ASR timestamp hint, the MCP OAuth client name,
  and the names of new backup, screenshot and media files. Storage keys use the new prefix too:
  `rokkahub_backups/` for S3 backups (the listing still includes the old `rikkahub_backups/` so
  earlier backups stay visible; WebDAV configs keep the path they were saved with) and
  `rokkahub_uploads/` for `RemoteFileStore`, whose old objects are simply no longer swept.
  When a merge brings in a new upstream string that names the app, rebrand it the same way.
- **No tracking or telemetry**: Firebase Analytics and Crashlytics are gone (Gradle plugins, BOM,
  the event logging in `ChatVM`, and the `GOOGLE_SERVICES_JSON` step in both workflows), so the
  app builds without `google-services.json`. The `google-services`, `firebase-bom` and
  `firebase-crashlytics` entries upstream keeps in `gradle/libs.versions.toml` are dropped on merge.
  The on-device `CrashHandler` and the in-app Request
  Logs page are untouched.
- **No phone-home**: the update checker (`updates.rikka-ai.com`) is removed together with the
  drawer's update card and the "pause for N days" reminder setting, as are `SponsorAPI`
  (`sponsors.rikka-ai.com`), the donate page with its reminder dialog, and the unused
  `api.rikka-ai.com` Retrofit. Only the SemVer comparator survives as `utils/Version.kt`. Upstream later
  added `DisplaySetting.updateCheckDisabledUntilEpochMillis` for that reminder; it is dropped on merge.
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
  starts a conversation bound to an explicit assistant without switching the selected one; the conversation starts with
  the workflow's prompt and none of the assistant's preset messages. `runWorkflow` puts the prepared conversation in a
  map, and the new `ChatService.createConversation()` hands it to the session when it is first initialised instead of
  making a new conversation for the selected assistant (which made "Run now" run on the wrong assistant). UI: "Workflows" under
  Settings → Models & Services (`SettingWorkflowsPage.kt`, assistants without workflows are hidden, "Places" entry
  on top), a "Workflows" row on the assistant page (`AssistantWorkflowsPage.kt`), the editor
  (`AssistantWorkflowDetailPage.kt`) and the place pages; routes `Screen.SettingWorkflows`, `SettingPlaces`,
  `SettingPlaceDetail`, `AssistantWorkflows` and `AssistantWorkflowDetail` in `RouteActivity.kt`. Tools that need
  approval can't be answered during a run. Runs are approximate by design; strings are English only.
  The assistant can manage its own workflows through the `workflow` local tool (`data/ai/tools/local/WorkflowTool.kt`,
  new option `LocalToolOption.Workflow`, off by default; the toggle is in a second "Rokka" group at the bottom of the
  Local Tools page where fork-specific tools go). One tool with `action` `list`/`create`/`update`/`delete`/`run`,
  limited to the assistant it runs for; flat trigger fields (`trigger_type`, `time`, `days`, `minutes`, `day_of_month`,
  `at`, `place_id`, `transition`), `update` is partial and edits a same-type trigger in place. Every action but `list`
  asks for confirmation (`needsApproval`). Writes go through `WorkflowManager`, which implements the new `WorkflowAccess`
  interface. `ChatToolFactory` passes the assistant id to `LocalTools.getTools`. `parseCalendarTime` in `CalendarTool.kt`
  became `internal` to parse `at`. Changing the trigger clears `lastRunAt` and re-enables a spent one-shot, which
  otherwise would never be scheduled again. Unit tested in `WorkflowToolTest`.
- **Workspace commands without confirmation** (downstream feature): a per-workspace whitelist lets the `workspace_shell`
  ("Execute Command") tool skip approval. It is stored as a JSON list of rules in a new `shell_command_whitelist` column on
  `WorkspaceEntity` (Room version 34 → 35, AutoMigration, schema `35.json` exported). A rule is matched literally against
  the trimmed command: `git status` approves only that exact command; `git status*` approves the command with any
  arguments, as long as the command starts with the prefix and continues with whitespace. Prefix rules apply only to a
  single simple command: they are skipped when the command contains, outside single quotes, `;`, `|`, `&`, a line break,
  `<`, `>`, `(`, `)`, a backtick or `$(` (also inside double quotes for the last two), so `ls; rm -rf ~` still asks.
  Exact rules have no such check. The rules only take effect while the Execute Command switch under Tool Approval is on;
  with it off nothing asks anyway. Logic is `data/ai/tools/ShellCommandWhitelist.kt` (unit tested); the only change in
  upstream tool code is the `needsApproval` lambda of the shell tool in `WorkspaceTools.kt`. UI: `WorkspaceShellWhitelistCard`
  under Tool Approval on the workspace's Basic tab (shown only when the switch is on), and a third button, "Always allow
  this command", on a pending Execute Command approval in the chat, which asks for confirmation, then saves the command as
  an exact rule and approves the call. Its callback is threaded through `ChatPage`, `ChatList`, `ChatMessage` and `ChatMessageTools` like
  `onToolAnswer`; `ChatVM` gets a `WorkspaceRepository` for it. The floating chat window does not offer the button.
  Caveats: a saved whitelist applies to tools created afterwards, not to the rest of a running turn; a prefix rule covers
  every argument of that command, so `rm*` approves deletions; commands that run other commands under their own name
  (`sh -c`, `xargs`, `env`, `sudo`, `find -exec`) are approved whole by a prefix rule for them; matching is by literal
  text, so different inner spacing asks again; a command that is itself a compound one can only be whitelisted as an
  exact rule. Strings are English only.
- **Hard-coded Chinese UI strings moved to resources** (downstream fix, 2026-12): about 90 strings that were written as
  Chinese literals are now string resources with English as the source: the TTS and ASR provider forms (StepFun voice and
  model labels, Volcengine, DeepSeek, Fish Audio), the workspace file editor and export errors, the MCP OAuth banners,
  chat drawer statistics, the Markdown table header, the share sheet, OCR status and the backup-restore failure toast,
  plus the search module's Doubao/Metaso descriptions. Chinese brand names (`火山引擎`, `智谱`, `豆包`, `秘塔`, `博查`)
  are English literals (`Volcengine`, `Zhipu`, `Doubao`, `Metaso`, `Bocha`). Every locale was missing translations for
  recent fork features (Workflows, Places, Lorebook AutoSuggest, token prices, OpenRouter identity, shell whitelist);
  all are filled in, and three truncated zh entries (`workflow_editor_place_hint`,
  `workspace_detail_shell_whitelist_desc`, `chat_message_tool_always_allow_hint`) were rewritten. Not converted: the
  debug page, `@Preview` samples, MiMo voice IDs such as `冰糖` (API identifiers), and fallback error texts in
  `WorkspaceDetailVM` / `WorkspaceRepository` and the MCP OAuth classes, which have no `Context` and now use English
  literals. Run `bun tools/i18n/src/cli.ts translate-missing` before committing a fork feature; it needs credit on the
  configured translation API, otherwise new keys stay English-only in every other locale.
- **Exported `WebServerService`** (downstream): `WebServerService` in `app/src/main/AndroidManifest.xml` is
  `android:exported="true"` with an `<intent-filter>` for `me.rerere.rikkahub.action.WEB_SERVER_START` and
  `me.rerere.rikkahub.action.WEB_SERVER_STOP` so automation apps such as Tasker can start and stop the web server.

## Database changes

Room stores the app's data in an SQLite database. The `version` in `AppDatabase.kt` tells Room which
table layout the app expects, and a database file survives app updates, so every change to a table or
column needs a version bump plus a migration that upgrades existing databases. Fork and upstream
changes to the same database compete for the same version numbers, which is why the rules below exist.

### Keep fork data out of `AppDatabase` when possible

Each fork change to a table costs a conflict in `AppDatabase.kt` and in `app/schemas/` on every later
upstream release that bumps the version. In order of preference:

1. **DataStore settings** (`PreferencesStore`/`SettingsFields`): free of database conflicts. Works for
   per-object settings keyed by ID (for example a map from workspace ID to a list). Used by Workflows
   and Places.
2. **JSON inside an existing upstream column**: no schema change, but only clean when that column
   already holds a JSON blob whose shape can take the extra field.
3. **A separate fork-owned database**: a new `@Database` class in its own file with its own version
   counter starting at 1. Upstream merges never touch it. Data can't be joined or linked across the two
   databases, so this suits standalone data, not anything that extends a conversation or message.
4. **A table or column in `AppDatabase`**: only when the feature must extend an upstream table
   relationally. Accept the merge work described below.

### Adding a schema change for a fork feature

1. Add the column or table to the entity and export the schema (the build writes `app/schemas/.../<version>.json`;
   commit that file).
2. In `AppDatabase.kt`, raise `version` by one, add `AutoMigration(from = <old>, to = <new>)` (with a
   `Migration_<old>_<new>` spec only if Room can't derive the change itself), and mark both lines with
   a `// Rokka` comment so they are easy to spot in a merge.
3. Add a `// Rokka` comment to the entity change as well, and record the change in this file.
4. The chain must stay unbroken: every version needs a migration from the version below it.

### Merging an upstream database bump

Upstream and the fork both change `version` and the `autoMigrations` list, so git conflicts in one
hunk of `AppDatabase.kt`. Let F be the number of fork schema changes made so far (currently 1: the
`shell_command_whitelist` column). The resolution is mechanical:

1. Set `version` to upstream's new number plus F.
2. Shift the `from` and `to` of every `AutoMigration` line upstream just added by F. Leave the
   fork's own `// Rokka` lines as they are.
3. Upstream's new `N.json` clashes with the fork's `N.json` of the same number. Keep upstream's
   content under the name `N + F`.json and leave the fork's file untouched.
4. Build once. Room checks at compile time that each migration can be generated and that its schema
   file exists, so a mistake there fails the build instead of the user's app. It does not catch a
   missing migration between two versions, and the app has no destructive fallback, so a gap crashes
   when the database is opened; count the `autoMigrations` entries against the versions in
   `app/schemas/` when renumbering. Consider a migration test next to `Migration_27_28_Test.kt` when
   the change is not a plain column addition.
5. Update F in this section if the merge or the release added a fork schema change.
