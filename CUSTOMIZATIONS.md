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
  Upstream's 3.4.1 made the S3 prefix a setting (`S3Config.path`, edited in the backup page's S3
  tab); its default and placeholder are `rokkahub_backups` in the fork, and `S3Sync` lists the
  configured path next to the legacy `rikkahub_backups/`.
  Upstream's 3.5.0 ChatGPT sign-in (`data/ai/account/ChatGPTAuth.kt`) registers the app with ChatGPT under an agent
  name, which shows up in the user's ChatGPT settings; `AGENT_NAME` is `RokkaHub` here (`// Rokka`, asserted in
  `ChatGPTAuthTest`). The three `setting_provider_page_chatgpt_*` strings were rebranded in every locale.
  When a merge brings in a new upstream string that names the app, rebrand it the same way.
- **No tracking or telemetry**: Firebase Analytics and Crashlytics are gone (Gradle plugins, BOM,
  the event logging in `ChatVM`, and the `GOOGLE_SERVICES_JSON` step in both workflows), so the
  app builds without `google-services.json`. The `google-services`, `firebase-bom` and
  `firebase-crashlytics` entries upstream keeps in `gradle/libs.versions.toml` are dropped on merge, as are the
  Firebase Analytics and Crashlytics imports that 3.5.0 put in `AppModule.kt` (the `android.content.Context` import
  next to them stays: upstream's `DocumentReader` needs it). The on-device `CrashHandler` and the in-app Request
  Logs page are untouched.
- **No phone-home**: the update checker (`updates.rikka-ai.com`) is removed together with the
  drawer's update card and the "pause for N days" reminder setting, as are `SponsorAPI`
  (`sponsors.rikka-ai.com`), the donate page with its reminder dialog, and the unused
  `api.rikka-ai.com` Retrofit. Only the SemVer comparator survives as `utils/Version.kt`. Upstream later
  added `DisplaySetting.updateCheckDisabledUntilEpochMillis` for that reminder; it is dropped on merge.
  The IM-mode profile page upstream added in 3.4.0 (`ui/pages/home/ProfilePage.kt`, `ProfileVM.kt`)
  shows the backup reminder card only: its `UpdateCard` and the VM's `UpdateChecker` parameter are
  dropped on merge, like the drawer's card.
- **No sponsor or affiliate content**: sponsor/reseller presets are dropped from
  `DEFAULT_PROVIDERS`, `RecommendedProviders.kt` and the "Recommended providers" sheet are deleted,
  and the hard-coded AiHubMix `APP-Code` and OpenRouter `X-Title`/`HTTP-Referer` headers are gone
  from `ai` and `mediagen`. The default TTS preset is OpenAI instead of AiHubMix and the SiliconFlow
  preset no longer links to a referral URL. Providers that users already configured are kept.
  Upstream keeps adding reseller presets (after 3.4.0: the built-in and recommended "砂糖酒馆" preset
  with its affiliate sign-up link; 3.5.0: the built-in "新希望" preset, which also brought the Firebase imports
  back); on merge they are dropped with the rest of the block, so
  `DefaultProviders.kt` resolves to the fork's side and `RecommendedProviders.kt` stays deleted. The
  presets' icons (`assets/icons/shatang.png`, `xinxiwang.png`) and their `AIIconMatcher` patterns are kept like the
  other sponsors' icons: they only render for a provider the user has configured themselves.
  Upstream's 3.5.0 provider categories are kept as they are: `data/datastore/ProviderCategory.kt` maps provider IDs
  to categories, including those of the sponsor presets, which only matters for a provider the user configured
  themselves, like the icons, and the `ProviderCategoryFilter` chips stay on the provider page. The registry's one
  reference to the dropped `SEAN_AI_PROVIDER_ID` val is the literal UUID with a `// Rokka` comment;
  `ProviderCategoryTest` checks `DEFAULT_PROVIDERS` only, and `SettingProviderPage.kt` keeps the filter and loses
  `RecommendProviderButton`/`Item`.
  After 3.5.1 upstream moved the STA1N preset to `cdn.sta1n.cn` and turned MIYU's sponsor slot into a top
  banner (`docs/sponsors/miyu-banner*.svg`); both were dropped on merge.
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
  `presetMessageNodes()` also applies the assistant's non-visual regexes to the preset messages and
  greetings by role (upstream copies them into a new conversation untransformed, so they never went
  through the output transformers or the send path).
  `TavernCardFields.kt` (same package) also folds the card's example dialogue and post-history/depth
  instructions into the system prompt, and `AssistantImporter.kt` accepts V1 cards (flat JSON without
  a `spec`, detected by shape) and uses the card image as the assistant's avatar.
- **SillyTavern Character Card Export** (downstream feature): "Export character card", the first entry of
  an assistant's item menu on the assistant page (`AssistantPage.kt`, one `// Rokka` action and one
  line each for the handler and the sheet), saves or shares the assistant as a character card PNG.
  `TavernCardExporter.kt` (`ui/pages/assistant/detail/`) writes a `chara_card_v2` card: `name`,
  `first_mes` (the first assistant preset message), `alternate_greetings`, and the system prompt. A
  prompt with the layout the importer writes is split back into `system_prompt`, `description`,
  `personality`, `scenario`, `mes_example` and `post_history_instructions`
  (`splitCardPrompt` in `TavernCardFields.kt`), so an imported card exports with its fields intact;
  any other prompt goes entirely into `description`. `utils/PngCharacterCard.kt` inserts the JSON as
  base64 into a `tEXt` chunk with the keyword `chara` (no `ccv3` chunk), the chunk
  `ImageUtils.getTavernCharacterMeta` reads. The image is the assistant's avatar when it is a local
  `file:`/`content:` image, scaled down to 1024 px; otherwise (`Avatar.Dummy`, an emoji or a remote
  URL) a 512 px violet square with the assistant's initial is drawn instead. The sheet and the file
  writing live in `TavernCardExport.kt` (same package). Left out on purpose: lorebooks
  (`character_book`), preset messages with the user role, and anything else a card has no field for.
  Tests: `TavernCardExporterTest`, `PngCharacterCardTest`.
- **Token cost** (downstream feature): `Model.inputPrice` / `cachedInputPrice` / `outputPrice` are an
  optional price in USD per 1M tokens, edited under the model's context length by
  `ModelTokenPriceEditor` (`ui/pages/setting/`). `data/ai/TokenCost.kt` turns a `TokenUsage` into a
  cost (cached tokens use the input price unless a cached price is set) and formats it. With
  `DisplaySetting.showTokenCost` (Settings → UI, "Show Token Cost") on, `ChatMessageNerdLine`
  shows the cost of the whole response after the context stats, and the date headers of the chat
  drawer (`ChatDrawerVM.dailyTokenCosts`, backed by the read-only `TokenCostDAO` on
  `usage_record`) show the day's total for the current assistant's requests (chat replies, context
  compression and title generation, i.e. the usage records carrying the assistant ID). Nothing is
  shown for models without both an input and an output price. The `java.time.LocalDate` import in
  `ChatDrawerVM` is marked `// Rokka` because upstream's 3.4.0 moved the date headers out of that
  file. In IM mode, which has no drawer, the same total is on the date headers of the home
  conversation list (`HomeVM.dailyTokenCosts`, `TokenCostDAO.allDailyTokenCosts`), summed over
  all assistants; translation, OCR and memory records, which carry no assistant, are left out
  there and in the drawer. The Statistics page gets a "Cost" section that follows the token
  usage range (`data/ai/CostStats.kt`, `ui/pages/stats/StatsCostSection.kt`, state in
  `StatsVM.costs`): total cost with an input/cached/output split, a daily (monthly for "All")
  bar chart, rankings by model, provider and source, and a note when some tokens of the period
  belong to models without a price. It counts every usage record, assistant or not. Upstream's 3.5.0
  `UsageSource.TOOL_APPROVAL` (the automatic approval reviewer) has a label in the source ranking like the fork's
  `LOREBOOK`. The token
  usage section gets a "By provider" ranking in the same file. Amounts are always plain
  decimals: a cent and up has two decimals, smaller ones four significant digits
  (`$0.00002412`, never `2.412e-05`).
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
  cancel is shown when the edit sheet reopens, not on each import. The chat picker sheet and the selected-chat row show the
  assistant's avatar in the per-assistant shape the IM-mode home list uses.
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
  `skipIfLate`, `precise`, `lastRunAt`) is stored in `Assistant.workflows` (no new DataStore key); `WorkflowTrigger` is a sealed
  class with `Scheduled` (time plus ISO weekdays, none selected means daily), `Interval` (minutes, 15 minimum),
  `Monthly` (clamped to the last day of short months), `Once` (disabled after it ran) and `Geofence` (a `Place` id
  plus enter or exit). `Place` (name, coordinates, radius) lives in `Settings.places`, a new key in
  `PreferencesStore`/`SettingsFields`. Schedule math is `service/workflow/WorkflowSchedule.kt` (unit tested).
  Scheduling uses AlarmManager, which needs no new permission for the default kind of alarm, and WorkManager (a declared
  dependency that upstream doesn't use) only to execute runs. `WorkflowScheduler.kt` registers one alarm per
  time-based workflow: `setAndAllowWhileIdle()` by default (inexact, wakes the device in Doze, no permission) and
  `setExactAndAllowWhileIdle()` for a workflow with `precise` set while `canScheduleExactAlarms()` is true (new
  `SCHEDULE_EXACT_ALARM` permission; on Android 13+ it is refused by default and asked for in system settings, until
  then the workflow falls back to the inexact alarm). The alarm intent carries the workflow ids, the due time, the
  trigger and the kind of alarm. `WorkflowAlarmReceiver` first registers the alarm for the next slot, counted from
  the slot that fired so a crash or failed run can't break the chain, then queues an expedited one-time job
  (`RUN_AS_NON_EXPEDITED_WORK_REQUEST`, network constraint, unique name `workflow-run:<assistant>:<workflow>` with
  `KEEP` so a run still going on isn't duplicated). The job holds a dataSync foreground notification while it runs.
  Alarms can't be read back, so the scheduler remembers each one (trigger tag, kind, time) in its own
  `rokka_workflow_alarms` preferences. Re-applying (at every process start and whenever workflows change) keeps a
  remembered alarm whose trigger and kind are unchanged until an hour after its time, since it is about to fire or
  firing; an older one never fired (a force-stop clears alarms) and is registered again for the next occurrence, which
  skips that slot. `WorkflowBootReceiver` handles `BOOT_COMPLETED` (forgets the remembered alarms first, because the
  reboot cleared them), `TIME_SET`, `TIMEZONE_CHANGED`, `MY_PACKAGE_REPLACED` and
  `SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` by re-applying. Jobs of the earlier WorkManager-delayed scheduling
  (`workflow-time` tag) are cancelled on every apply. Unit tested in `WorkflowSchedulerTest` (keep-or-replace rule) and
  `WorkflowScheduleTest` (next slot after a fired alarm).
  Geofences use `LocationManager.addProximityAlert`,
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
  making a new conversation for the selected assistant (which made "Run now" run on the wrong assistant). It also
  forwards the `assistantId` that upstream's 3.4.0 passes down from `initializeConversation` (IM mode names the
  assistant to create a new chat for) to `newConversation`; a workflow's prepared conversation still wins. UI: "Workflows" under
  Settings → Models & Services (`SettingWorkflowsPage.kt`, assistants without workflows are hidden, "Places" entry
  on top), a "Workflows" row on the assistant page (`AssistantWorkflowsPage.kt`), the editor
  (`AssistantWorkflowDetailPage.kt`) and the place pages; routes `Screen.SettingWorkflows`, `SettingPlaces`,
  `SettingPlaceDetail`, `AssistantWorkflows` and `AssistantWorkflowDetail` in `RouteActivity.kt`. Tools that need
  approval can't be answered during a run. Runs are approximate by default; the editor's "Use precise time" switch (off by default) makes a time-based workflow use an exact alarm, with a button to the system screen when the app isn't allowed exact alarms. Strings are English only.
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
  upstream tool code is the `needsApproval` lambda of the shell tool in `WorkspaceTools.kt`, which since upstream's
  3.5.0 multi-workspace refactor checks the whitelist of the workspace the call is bound to
  (`targets.needsApproval("workspace_shell", input) && !isShellCommandWhitelisted(input, targets.resolve(input).entity.shellCommandWhitelist())`).
  The whitelist is written through `WorkspaceDAO.updateShellCommandWhitelist` (`// Rokka`): upstream's 3.5.0 `insert`
  is create-only and whole-row write-backs are forbidden there, as they would overwrite a concurrently written
  `sandbox_id`. UI: `WorkspaceShellWhitelistCard`
  under Tool Approval on the workspace's Basic tab (shown only when the switch is on), and a third button, "Always allow
  this command", on a pending Execute Command approval in the chat, which asks for confirmation, then saves the command as
  an exact rule and approves the call. Its callback is threaded through `ChatPage`, `ChatList`, `ChatMessage` and `ChatMessageTools` like
  `onToolAnswer`, carrying the `workspace` label of the tool call (`ChatMessageTools` reads the argument), since upstream's
  3.5.0 wraps tool content in `QuotableContent` there; `ChatVM.alwaysAllowShellCommand` resolves the workspace by the
  label's `#id8` suffix through `workspaceIds` (the primary workspace when it doesn't match) and gets a
  `WorkspaceRepository` for it. The floating chat window does not offer the button.
  Caveats: a saved whitelist applies to tools created afterwards, not to the rest of a running turn; a prefix rule covers
  every argument of that command, so `rm*` approves deletions; commands that run other commands under their own name
  (`sh -c`, `xargs`, `env`, `sudo`, `find -exec`) are approved whole by a prefix rule for them; matching is by literal
  text, so different inner spacing asks again; a command that is itself a compound one can only be whitelisted as an
  exact rule. Strings are English only.
- **Hard-coded Chinese UI strings moved to resources** (downstream fix, 2026-12): about 90 strings that were written as
  Chinese literals are now string resources with English as the source: the TTS and ASR provider forms (StepFun voice and
  model labels, Volcengine, DeepSeek, Fish Audio), the workspace file editor, the MCP OAuth banners,
  chat drawer statistics, the Markdown table header, the share sheet, OCR status and the backup-restore failure toast,
  plus the search module's Doubao/Metaso descriptions. Chinese brand names (`火山引擎`, `智谱`, `豆包`, `秘塔`, `博查`)
  are English literals (`Volcengine`, `Zhipu`, `Doubao`, `Metaso`, `Bocha`). Every locale was missing translations for
  recent fork features (Workflows, Places, Lorebook AutoSuggest, token prices, OpenRouter identity, shell whitelist);
  all are filled in, and three truncated zh entries (`workflow_editor_place_hint`,
  `workspace_detail_shell_whitelist_desc`, `chat_message_tool_always_allow_hint`) were rewritten. Not converted: the
  debug page, MiMo voice IDs such as `冰糖` (API identifiers), and fallback error texts in
  `WorkspaceDetailVM` / `WorkspaceRepository` and the MCP OAuth classes, which have no `Context` and now use English
  literals. Upstream later localized the workspace detail page itself (`WorkspaceError` with `workspace_detail_*` keys,
  2026-12-20 merge); the fork's export-selection keys and its `Context` shim in `WorkspaceDetailVM` /
  `WorkspaceDetailPage` were dropped for upstream's, and of the VM's literals only the terminal's `"Command failed"`
  remains. Upstream's 3.5.1 localized the workspace file editor's failure texts as well (`toWorkspaceError` with
  `workspace_detail_open_source_failed` and `workspace_ssh_editor_save_failed`); the fork's
  `workspace_file_editor_read_failed` and `_save_failed` keys were dropped for them (2026-12-30 merge). The `@Preview` sample data (`ChartCard`, `Tag`, `CardGroup`, `DataTable`, `AIIcon`) and the Assistant →
  Prompts template-preview sample messages (`AssistantPromptPage`) are English literals rather than resources
  (2026-12-20). Run `bun tools/i18n/src/cli.ts translate-missing` before committing a fork feature; it needs credit on the
  configured translation API, otherwise new keys stay English-only in every other locale. The same applies to strings
   upstream adds later: the MCP server detail page's server info, OAuth and skills texts, and the MCP page's
   authorization texts, are resources (`setting_mcp_page_*`, 2026-12-26 merge); the eight nickname-lock and
   `workflow_editor_precise*` keys that had stayed English-only are translated, and five never-used keys
   (`place_page_*`, `workflow_editor_place_none`, `workflow_page_no_prompt`) are removed.
- **Per-assistant nicknames** (downstream feature): `Assistant.lockedUserNickname` (nullable, `null` = not
  locked; a field on the assistant, so no DataStore key and no schema change, and it is included in backups) holds the
  user nickname an assistant uses instead of the global `DisplaySetting.userNickname`, which is left untouched and stays
  the name of every unlocked assistant. The resolver is `Assistant?.userNicknameOr(global)` in
  `data/model/AssistantNickname.kt` (unit tested in `AssistantNicknameTest`). UI: an open-lock icon
  (`HugeIcons.LockKeyholeOpen`, default tint) right of the pen next to the user's name in the chat drawer (`ChatDrawer.kt`). Tapping
  it saves the name currently shown (the default name if the global one is blank) to the assistant of the open
  conversation (`current.assistantId`, so a chat keeps its own name when it belongs to another assistant than the
  selected one), toasts "User name X locked on this assistant" and shows the matching closed padlock (`HugeIcons.LockKeyhole`) in green (fixed `NicknameLockedTint`); tapping the closed lock clears
  the field and toasts that the global name is used again. While locked, the pen and the name open the edit dialog with
  the locked name and save to the assistant (blank falls back to the default name); while unlocked they edit the global
  name as before. Readers of the nickname: the drawer header (the open conversation's assistant), the user avatar under
  each message (`ChatMessage.kt`, the message's assistant) and the `{{user}}` / `{{nickname}}` placeholders
  (`PlaceholderTransformer.kt`, the request's assistant). The IM-mode home search bar and the profile page have no
  assistant context and keep showing the global name, without a lock icon. Strings are English only.
- **Floating chat status colors** (downstream feature): while the floating chat bubble generates, a stroke around the
  morphing logo outline breathes (2–4 dp, alpha 0.4–1, 900 ms, reversed) in the color of
  `FloatingChatUiState.phase`, and the corner that later shows the result badge shows the phase icon on the
  same color. Running a tool is yellow, thinking purple, writing blue, waiting for the first output grey, and a
  `processingStatus` (retry after a network error) is orange and wins over the phase. The panel header's
  `ContainedLoadingIndicator` uses the same color. The colors are fixed (light and dark variant each), not theme
  colors, so they don't follow the user's seed. All of it is `ui/floating/FloatingPhaseStyle.kt` (mapping unit
  tested in `FloatingPhaseKindTest`); `ChatFloatingContent.kt` has three `// Rokka` lines (ring modifier, badge,
  spinner color). The ring is a plain stroke, no blur, like the logo's shadow. The badges shown when nothing
  generates (awaiting approval, done, failed) are unchanged. No strings.
- **Exported `WebServerService`** (downstream): `WebServerService` in `app/src/main/AndroidManifest.xml` is
  `android:exported="true"` with an `<intent-filter>` for `fi.naskali.rokkahub.action.WEB_SERVER_START` and
  `fi.naskali.rokkahub.action.WEB_SERVER_STOP` so automation apps such as Tasker can start and stop the web server.
  The actions are under the fork's application ID so they can't resolve to upstream's app; Tasker users can also
  target the package `fi.naskali.rokkahub` explicitly. The names and the mapping to the service's own actions are in
  `service/RokkaWebServerActions.kt`; `WebServerService.onStartCommand` lists them next to its own actions, and a stop that
  arrives while the server is off ends the service itself, since no state observer exists to do so.
  `START` without extras uses the port and localhost-only values saved in the web server settings; send no extras from
  Tasker. The in-app callers still pass `port` and `localhost_only` themselves. Start it with `startForegroundService`.
  Unlike the settings page, an external `START` does not switch the web server setting on, so the server is not
  restarted after a reboot until it is started in the app.
- **Upstream database migrations run one version later** (merge mechanics, 2026-12): the fork's first schema change took
  34 → 35, the number upstream's next step uses, so upstream's steps from 34 on are shifted by one here ("Database
  changes" below has the numbering). Upstream's migration files stay byte-identical to upstream:
  `data/db/RokkaMigrations.kt` re-labels them (upstream's `Migration_34_35` runs as 35 → 36), and
  `AppDatabaseFactory.builder` registers the wrappers as the first entries of its list. An `AutoMigration` upstream
  adds needs no wrapper, only the shifted numbers: upstream's 35 → 36 (3.5.0, `sandbox_config` and `sandbox_id` on
  `workspaces`) is `AutoMigration(from = 36, to = 37)` here, the last entry of the list. `builder` is the part of
  `create` up to and including the migrations, so that a test opens a database exactly as the app does; the fork's
  `AutoMigration` is likewise the first entry of the `autoMigrations` list in `AppDatabase.kt`. Upstream's device test
  `Migration_34_35_Test.kt` is dropped, as it targets upstream's slot. `RokkaMigrationsTest`
  (`app/src/test/java/me/rerere/rikkahub/data/db`) takes over: a Robolectric test (`testImplementation(libs.robolectric)`)
  that creates a database of every exported schema from 33 on, seeds it and opens it with the app's migrations, so a
  broken chain fails `./gradlew test` instead of a user's app. Robolectric downloads its Android runtime jar from
  Maven Central on the first run.

## Merging upstream

`git fetch upstream && git merge <tag>`: a merge, never a rebase, since the fork's history is published. Upstream's
`AGENTS.md` has the build and test commands; this section is what the fork decides on top. The database has a section
of its own below.

### Where a fork change goes

Git merges line by line, so where a fork edit sits decides whether the next upstream release conflicts with it.

1. **New code in new files.** Fork logic lives in files upstream doesn't have. The hook into upstream code is as few
   lines as possible and marked `// Rokka`, so a conflict there is resolved by keeping those lines.
2. **Never copy or renumber an upstream file.** The 3.4.0 merge first copied `Migration_34_35.kt` as
   `Migration_35_36.kt`; a dry run showed every later upstream fix to that file conflicting in three places. Wrap
   upstream's file from a fork file instead (`RokkaMigrations.kt`).
3. **In a list upstream appends to, fork entries go first.** Upstream adds at the end, so a fork entry at the end
   conflicts on every release, and one at the top does not collide with upstream's appends:
   `*RokkaMigrations.ALL` in `AppDatabaseFactory.builder` and the fork's `AutoMigration` in `AppDatabase.kt` are
   there for that reason. Where an edit has to go inside an upstream block, keep it to one line and away from the
   block's last line.
4. **Delete rather than disable.** Removed features (`UpdateChecker.kt`, `UpdateCard.kt`, Firebase, donations, update
   notices) stay deleted, and new upstream code that uses them is stripped on merge.

### Conflicts to expect

From the 3.4.0 merge, the post-3.4.0 merges, the 3.4.1 merge, the post-3.4.1 merges, the 3.5.1 merge and from dry runs of a hypothetical upstream 36 against the current tree:

| File | Why | Resolution |
| --- | --- | --- |
| `app/schemas/**/N.json` | Both sides add the same number. | Keep the fork's file: `git checkout --ours <file>`, then "Merging an upstream database bump". |
| `AppDatabase.kt` | Both sides change `version`. | Upstream's number plus F. The fork's `AutoMigration` lines are at the top of the list and merge on their own. |
| `AppDatabaseFactory.kt`, when upstream added a hand-written migration | Upstream adds an import and a list entry where the fork removed `Migration_34_35`. | Take upstream's two new lines, not the reappearing `Migration_34_35` ones, and wrap the new migration in `RokkaMigrations.kt`. |
| `res/values-*/strings.xml` | Both sides add keys. | Keep both sides, then `grep -o 'name="[^"]*"' \| sort \| uniq -d`: a key both sides define fails the resource build, so drop the fork's definition. |
| Upstream files where the fork replaced hard-coded strings (2026-12: `WorkspaceDetailPage.kt`, `WorkspaceDetailVM.kt`; 2026-12-30: `WorkspaceFileEditorPage.kt`) | Upstream localizes the same literals itself. | Take upstream's side, drop the fork's keys for them, and keep only the fork feature the file carries (there `setShellCommandWhitelist`, `// Rokka`). In the file editor, keep one `R` import: upstream moved it to line 3 and the fork's copy stayed at its sorted place. |
| `SearchService.kt` (`TYPES`) | The fork keeps the RikkaHub search provider and Latin brand names; upstream removed `RikkaHubOptions` from the list. | Keep the fork's list. The provider stays addable on purpose. |
| `SettingMcpPage.kt`, `SettingMcpDetailPage.kt` | Upstream reworks the pages and still writes their new texts as Chinese literals. | Take upstream's layout and move its literals to `setting_mcp_page_*` keys; the fork's existing OAuth keys are reused. |
| `SettingProviderPage.kt` (3.5.1) | Upstream adds the `ProviderCategoryFilter` chips where the fork deleted the "Recommended" sheet. | Keep the filter and `label()`, drop `RecommendProviderButton`/`Item` and their imports. The `@Composable` that ends upstream's hunk belongs to `ImportProviderButton`, and `rememberScrollState` stays imported. |
| `WorkspaceTools.kt`, `ChatMessageTools.kt`, `ChatMessage.kt`, `ChatList.kt`, `ChatPage.kt`, `ChatVM.kt` (3.5.1) | Upstream's multi-workspace refactor and its `QuotableContent` wrapper land on the whitelist's `needsApproval` lambda and on the "Always allow" callback. | Keep upstream's structure and re-apply the fork line inside it ("Workspace commands without confirmation"). |
| `GoogleProvider.kt`, `InteractionsAPI.kt` (3.5.1) | Upstream's `toJsonRequestBody()` next to the fork's removed `configureReferHeaders`. | Take upstream's body; the headers stay gone. |
| `UsageRecorder.kt`, `StatsPage.kt` (3.5.1) | Both sides add a `UsageSource` arm (`LOREBOOK`, `TOOL_APPROVAL`). | Keep both; the fork-only `StatsCostSection.kt` needs the new arm too. |
| `AssistantBasicPage.kt` (3.5.1) | Both sides fixed the background opacity slider, upstream with the same expression. | Take upstream's side; the fork's fix stopped being a difference. |
| `AppModule.kt` (3.5.1) | Upstream's Firebase imports come back. | Drop them, keep the `Context` import. |
| `DataSourceModule.kt` (3.5.1) | Both sides append a DI provider at the end of the list. | Keep both, the fork's first. |
| `Markdown.kt` (3.5.1) | Upstream drops the `R` import the fork's table, copy and download strings still use. | Re-add `import me.rerere.rikkahub.R` with `// Rokka`. |
| Upstream code that refers to what the fork dropped, without a conflict marker (3.5.1: `ProviderCategory.kt` and `ProviderCategoryTest.kt` use `SEAN_AI_PROVIDER_ID` and `RECOMMENDED_PROVIDERS`; `WorkspaceRepository.kt` used the removed `WorkspaceDAO.upsert`) | It compiles against upstream's tree, not the fork's. | The Kotlin compile finds it. Inline the value or follow upstream's new API with `// Rokka`: the literal UUID there, a column `UPDATE` (`updateShellCommandWhitelist`) here. |
| Files the fork deleted | Upstream changes them or adds new uses (3.4.0: `ProfilePage`, `ProfileVM`). | Keep them deleted, strip the uses. |
| `app/build.gradle.kts` | The fork's `applicationId`, version suffix and removed Firebase; upstream's new dependencies. | Keep the fork's lines, take upstream's dependencies. |
| Files carrying the fork's S3 prefix (3.4.1: `S3Sync.kt`; `S3Config.kt` and `S3Tab.kt` merged on their own) | Upstream made the prefix a setting (`S3Config.path`, `backupPrefix()`). | Take upstream's `backupPrefix()` for writing and filtering, make the fork's `rokkahub_backups` the default and the placeholder, and keep listing the legacy `rikkahub_backups/` next to the configured path. |
| `README.md`, `README_ZH_*.md`, `docs/` | The fork rewrote `README.md`, deleted the translated READMEs, and carries no sponsor content (after 3.5.1: upstream adds `docs/sponsors/` banners). | Take the fork's side; remove promotion that upstream adds back (sponsors, donations, downloads, star history). |
| Files fork features hook into (`ChatService.kt`, `ChatDrawerVM.kt`, `ChatMessageNerdLine.kt`, `ChatDrawer.kt`) | Upstream reworks the same method. | Keep both behaviours. The fork's unit tests (`WorkflowToolTest`, `ShellCommandWhitelistTest`, `SettingsFieldsTest`) tell whether its part survived. |

A conflict in an import block can leave an import in twice (3.4.0: `Markdown.kt`), which fails the Kotlin compile.
After resolving, `grep -n '^<<<<<<<\|^>>>>>>>'` over the conflicted files must be empty.

### After resolving

1. `./gradlew spotlessApply`. It formats the Kotlin files that differ from `origin/master`, which after a merge is
   everything the merge touched; upstream's files are clean under the same rules, so only resolved files change.
2. `./gradlew :app:testGithubDebugUnitTest assembleGithubDebug`. `RokkaMigrationsTest` is part of the unit tests, so
   the database upgrade is covered. `./gradlew test` adds the other modules; `oauth`
   (`OAuthLoopbackCallbackServerTest`) has a failure that predates the fork's merges (checked against the tree before
   3.4.0), and since 3.5.0 so does `workspace` (`SandboxSessionsTest`: `ConnectException` to the MockWebServer it
   starts; the same 25 of 98 fail on upstream's own 3.5.1 tree here), so only new failures matter.
3. Check that nothing of the fork was lost:
   - `git diff <tag> --stat` is the fork's whole delta. It must have grown only by what the merge adds on purpose.
   - Fork-only string keys: list the keys in `app/src/main/res/values/strings.xml` that the tag lacks
     (`comm -23` of the two `grep -o 'name="[^"]*"'` lists) before merging, and check after it that every one is
     still there. 252 keys after the 2026-12-30 merge.
   - Koin definitions: a `single { }` dropped while resolving a DI module still compiles (its import stays)
     and the unit tests don't build the graph, so it only shows as `InstanceCreationException` at runtime
     (3.5.1: upstream's `ToolApprovalReviewer`, which crashed `ChatVM` on start). After resolving `di/`, list the
     removed lines (`git diff <tag> -- app/src/main/java/me/rerere/rikkahub/di/`) and check they are intended
     removals only; when a device is at hand, install the debug APK and open a chat.
4. Version in `app/build.gradle.kts`: `versionName` is the upstream version, the build appends `-<build>`
   (`rokkaLocalBuild`, 1 unless the release workflow sets it), and `versionCode` goes up. Tags are
   `<upstream version>-<build>`, without a `v`.
5. Update this file: the list of differences, and the chain at the end of "Database changes" if the version moved.
   Commit with a message that lists every resolution and its reason.

## Database changes

Room stores the app's data in an SQLite database. The `version` in `AppDatabase.kt` tells Room which
table layout the app expects, and a database file survives app updates, so every change to a table or
column needs a version bump plus a migration that upgrades existing databases. Fork and upstream
changes to the same database compete for the same version numbers, which is why the rules below exist.

### Keep fork data out of `AppDatabase` when possible

Every fork schema change adds one `// Rokka` `AutoMigration` line to `AppDatabase.kt` and one file to
`app/schemas/`, and that file conflicts once, when upstream reaches the same number. That is cheap but not free, and
a broken migration costs users their data, so in order of preference:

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

### Version numbering

The fork's version is upstream's plus F, where F is the number of schema changes the fork has released (currently 1,
`shell_command_whitelist`). A fork step is always released at the top of the chain, so the fork's steps come first and
upstream's follow with their numbers shifted by the F of the moment; upstream's steps below the fork's first one keep
their numbers (`Migration_6_7` runs at 6 → 7 here too). A wrapper in `RokkaMigrations.kt` keeps the numbers it was
written with; F only counts for the next upstream step that arrives.

Room only matches `from` and `to`, so the size of the numbers means nothing to it, and the chain is one increasing
sequence that both sides keep adding to, so whatever the numbers, each new step still has to be placed before or
after the other side's latest one. The fork's rule is release order. An offset applied from version 1 (1000 and up)
would renumber every upstream step and every schema file. An offset applied only from the fork's first change
costs the same as F for every upstream step; its one gain is that upstream's `N.json` never collides with a fork
schema file, against a jump in the chain and an `app/schemas/` that collects upstream's files, which are not fork
versions, beside the fork's own. The collision is a `git checkout --ours`, and keeping the wrong file fails
`RokkaMigrationsTest` (the fork's columns go missing from the upgraded database; checked). Upstream's plus F it is.

### Adding a schema change for a fork feature

1. Add the column or table to the entity with a `// Rokka` comment and export the schema: the build writes
   `app/schemas/.../<version>.json`. Commit that file.
2. In `AppDatabase.kt`, raise `version` by one and add `AutoMigration(from = <old>, to = <new>)` (with a
   `Migration_<old>_<new>` spec only if Room can't derive the change itself) as the first `// Rokka` line of the
   `autoMigrations` list, above the previous fork step. Fork lines in that file stay at the top of their list.
3. The chain must stay unbroken: every version needs a migration from the version below it.
4. Run `./gradlew :app:testGithubDebugUnitTest`. `RokkaMigrationsTest` upgrades every exported schema, the previous
   release's included, through the new step. If the migration reads or writes data, give `assertUpgraded` rows that
   show it, as the preview and whitelist rows do.
5. Record the change in this file. F goes up by one.

### Merging an upstream database bump

Let F be the number of fork schema changes released so far (currently 1) and N upstream's new version. Upstream's
`version`, migrations and schema file all conflict; the resolutions are these:

1. `AppDatabase.kt`: set `version` to N + F, keeping the `// Rokka` comment. Shift the `from` and `to` of every
   `AutoMigration` upstream added by F; they arrive at the end of the list, below the fork's lines.
2. A hand-written migration upstream added, `data/db/migrations/Migration_<a>_<b>.kt`: take the file as it is, it
   merges untouched, and never edit it. In `RokkaMigrations.kt`, add to `ALL` an entry that delegates to it:
   `object : Migration(a + F, b + F) { override fun migrate(db: SupportSQLiteDatabase) = Migration_<a>_<b>.migrate(db) }`.
   Never register upstream's object in `AppDatabaseFactory`: its slot is the fork's own step, and Room only logs
   "Overriding migration" when two migrations claim a slot, so the fork's step would silently not run. Upstream's
   device test for it, `Migration_<a>_<b>_Test.kt`, targets upstream's slot; drop it.
3. `app/schemas/`: upstream's `N.json` conflicts with the fork's `N.json`. Keep the fork's
   (`git checkout --ours`), build once, and commit the `N + F.json` that KSP exports. Diff it against upstream's
   (`git show <tag>:app/schemas/me.rerere.rikkahub.data.db.AppDatabase/N.json`): apart from `version` and
   `identityHash`, only the fork's columns may differ. Never copy upstream's file under the new name; only the build
   gets the merged schema right.
4. Run `./gradlew :app:testGithubDebugUnitTest`. `RokkaMigrationsTest` creates a database of every schema from 33
   on, with rows in the tables the migrations touch, and opens it through `AppDatabaseFactory.builder`. Room runs
   the chain and checks the result against the entities, and the test then compares the identity hash with the
   exported current schema. That fails on a missing or misnumbered step, on upstream's object registered in place of
   the fork's, and on an upstream migration that recreates a table the fork extended and drops a fork column with
   it; in the last case write a fork-owned migration for that step instead of a wrapper. To exercise the new step
   with other data, extend the rows in `assertUpgraded`.
5. Update F in this section and the chain below.

The chain after the 3.5.1 merge ends in `AutoMigration` 33 → 34 (upstream), `AutoMigration`
34 → 35 (`// Rokka`, `shell_command_whitelist`), 35 → 36 (`RokkaMigrations`, upstream's `Migration_34_35` with the
`preview` column and its backfill) and `AutoMigration` 36 → 37 (upstream's 35 → 36, `workspaces.sandbox_config` and
`sandbox_id`), with schema files 1 to 37 in `app/schemas/`.
