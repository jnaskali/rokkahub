<div align="center">
  <img src="docs/icon.png" alt="App Icon" width="100" />
  <h1>RokkaHub</h1>
  <a href="https://github.com/jnaskali/rokkahub/releases"><img src="https://img.shields.io/github/v/release/jnaskali/rokkahub" alt="version tag"/></a>
  <a href="https://github.com/rikkahub/rikkahub/releases"><img src="https://img.shields.io/github/v/release/rikkahub/rikkahub?label=upstream&color=%2357B9FF" alt="upstream version tag"/></a>
  <a href="https://github.com/jnaskali/rokkahub/actions/workflows/daily-build.yml"><img src="https://img.shields.io/github/actions/workflow/status/jnaskali/rokkahub/daily-build.yml" alt="build status"/></a>
  <a href="https://github.com/jnaskali/rokkahub/releases"><img src="https://img.shields.io/github/downloads/jnaskali/rokkahub/total" alt="download counter"/></a>

A personal fork of [RikkaHub](https://github.com/rikkahub/rikkahub) — a native Android LLM chat
  client that supports different LLM providers — with small extras, and without tracking, analytics
  or sponsor content.

[Website](https://jnaskali.github.io/rokkahub/) · [Releases](https://github.com/jnaskali/rokkahub/releases) · [Customizations](CUSTOMIZATIONS.md)

</div>

## 🌿 About this fork

Rokka is a downstream fork of [RikkaHub](https://github.com/rikkahub/rikkahub). I plan to merge upstream changes regularly
and only add a small set of features on top, keeping downstream customizations simple, isolated, and easy to merge.

> [!NOTE]
> ["Rikka Rokassa"](https://en.wiktionary.org/wiki/rikka_rokassa)
> IPA: /ˈrikːɑ ˈrokɑsːɑ/ — (Finnish, idiomatic) an insignificant detail, just one thing among many

Design informed by [rikkaST](https://github.com/yufanx79-gif/rikkaST), [rikkahub-plus](https://github.com/heikeyangle-code/rikkahub-plus) and [rikkahub-sillytavern-android](https://github.com/MiaoWuNYA/rikkahub-sillytavern-android). The full list of differences to upstream is tracked in [CUSTOMIZATIONS.md](CUSTOMIZATIONS.md). Additions and
removals are listed in the [Fork features](#-fork-features) section below.

## 📲 How to Use

### Installation

RokkaHub is distributed as signed APKs on the [releases page](https://github.com/jnaskali/rokkahub/releases)
and needs Android 8.0 or newer.

> [!TIP]
> **Recommended install method: Obtainium**
> 
> [Obtainium](https://github.com/ImranR98/Obtainium) is an open-source app that installs apps directly
> from their GitHub releases and keeps them up to date: no store account, no APK mirror, and you get
> the latest RokkaHub whenever a new release is published.

#### Install with automatic updates

1. Install Obtainium from its [releases page](https://github.com/ImranR98/Obtainium/releases) or from
   F-Droid.
2. Tap **Add app**, keep **GitHub** as the source and enter `https://github.com/jnaskali/rokkahub`.
3. Obtainium picks the APK from the latest release; tap **Install** and confirm the prompts.

Obtainium then checks for new releases in the background and offers the update. It follows the stable
releases; the nightly pre-release is not tracked by default.

#### Manual download

1. Open the [releases page](https://github.com/jnaskali/rokkahub/releases) on your Android device and go to the latest release.
2. Download `rokkahub-<version>-arm64-v8a.apk`. The other files are for development and not needed for regular use.
3. Open the downloaded APK and confirm the installation. The first time, Android asks you to allow
   installing apps from your browser or file manager.

Installing a newer release over an existing installation keeps your data, but you have to check for
new releases yourself.

> [!NOTE]
> The **Nightly build** pre-release on the same page is rebuilt automatically from the latest
> upstream changes and also carries `x86_64` and universal APKs. It is a development build that may
> be unstable and is meant for testing only.

## 🧭 Getting started

1. **Register** with an online AI Provider, such as NanoGPT (5% discount with referral: https://nano-gpt.com/r/4FzfNdDy if you want to support me) or TensorX.
2. **Add funds** for Pay-As-You-Go or a Subscription (e.g. 11€/m for NanoGPT) with your chosen provider.
   Alternatively, use a free provider with OpenRouter (be aware that your chat contents will be utilized with free models).
3. **Configure** a new OpenAI Provider in RokkaHub and enter the Base Url (e.g. https://nano-gpt.com/api/v1) and your personal apikey from the AI provider.
   - Optional: Set additional privacy settings like <abbr title="Zero Data Retention - no logging of chat content">ZDR</abbr> in the AI provider website settings.
4. **Select the models** you wish to use (e.g. [TEE/qwen4-35b-a3b-uncensored](https://nano-gpt.com/models/text/TEE/qwen4-35b-a3b-uncensored) for a cheap, capable and unrestricted model with <abbr title="Zero Data Retention - no logging of chat content">ZDR</abbr> privacy).
5. Chat away!

## ✨ Fork features

Additions and changes on top of upstream RikkaHub, grouped by theme.

### Agentic

- ⌨️ **Commands whitelist** — Allow list for shell commands that can run without confirmation, configured under Tool Approval in workspace settings or via "Always allow this command" on a pending approval.
- 🔁 **Workflows** — Run automated prompts at set times or when entering/leaving a location (configured under Settings → Workflows or on an assistant), with audible notifications for results. Turn on the Workflows local tool on the assistant to let the AI create, edit, delete or run them for you, with confirmation on each change. Runs start within about a quarter of an hour of the scheduled time; turn on "Use precise time" in the workflow editor to run at the exact minute instead (off by default, uses more battery).
- 🧠 **Delete and reset memory** — A button at the bottom of Manage Memory deletes every memory of the store, allowing you to have Dreaming read all your chats again.

### Storytelling

- 💌 **SillyTavern cards with multiple greetings** — Importing a SillyTavern character card picks up all of its greetings, so a new chat can switch between them like regenerated replies, and you can edit, reorder or add greetings on the assistant's prompt page. Example dialogue and extra instructions are folded into the system prompt, the card image becomes the avatar, and V1 cards work too.
- 💌 **SillyTavern character card export** — Open an assistant's menu on the assistant page and choose "Export character card" to save or share it as a character card PNG, with its avatar, greetings and prompt. A card you imported keeps its fields; any other assistant is exported with its whole prompt as the description.
- 📖 **Lorebook AutoSuggestions** — The wand button in the Edit Lorebook screen sends a chat's history and the lorebook's current entries to an AI model you pick, then lists the entries it suggests adding or updating. Review, edit and import them one by one or all at once.
- 🔐 **Per-assistant nicknames** — Tap the open lock next to your name in the chat drawer to use a different nickname with that assistant; other assistants keep your usual one. While locked, the pen edits the locked name.

### General

- 💵 **Token cost** — Shows per-message costs and daily totals (across all your assistants in IM mode) in the chat list, plus a Cost section on the Statistics page with daily, monthly and per-provider breakdowns, for pay-as-you-go AI providers (default off, enable in UI Preferences). Fetches prices automatically for OpenRouter, NanoGPT and TensorX.
- ✒️ **Italic and strikethrough colors** — "Emphasize Italic Text" and "Red Strikethrough Text" switches under UI Preferences make `*italic*` and `~~strikethrough~~` text stand out in chat messages, reasoning and tool details (default off).
- 🔒 **No tracking, telemetry or sponsorship** — Firebase Analytics and Crashlytics are removed, while the on-device crash handler and in-app Request Logs remain. Affiliate providers, update checks and other phone-home features are gone, export watermarks are stripped, and HTTP headers containing API keys are only logged in debug builds.
- 🛠️ **Fixes** — Added missing translations across locales, fixed Manage Lorebooks opening the wrong tab, and made chat titles, memories and suggestions follow the conversation's language instead of the device locale.
- 🤖 **Web server automation** — Start and stop the built-in web server from automation apps such as Tasker with the intents `fi.naskali.rokkahub.action.WEB_SERVER_START` and `fi.naskali.rokkahub.action.WEB_SERVER_STOP`.
- 🫧 **Floating chat status colors** — While the floating chat icon is over another app, a pulsing ring and badge show what the reply is doing: running a tool (yellow), thinking (purple), writing (blue), waiting (grey) or retrying (orange).

## 📦 Included Features

Everything upstream RikkaHub offers is included:

- 🎨 Material 3 Expressive design
- 📦 Workspace: a proot-based Linux agent environment
- 📱 Phone Use: let the AI operate your phone
- 🎬 Media generation (image and video)
- 🔄 Multiple AI Provider Support: custom API / URL / models (all OpenAI, Google, Anthropic compatible api)
- 🖥️ Web access for multi-platform use
- 🛠️ MCP and Skills support
- 📝 Markdown Rendering (with code highlighting, Latex formulas, tables, Mermaid)
- 🔍 Search capabilities (Exa, Tavily, Zhipu, LinkUp, Brave, Perplexity, etc.)
- 🧩 Prompt variables (model name, time, etc.)
- 🤳 QR code export and import for providers
- 🤖 Agent customization
- 🧠 File-based memory
- 📝 AI Translation
- 🌐 Custom HTTP request headers and request bodies
- 💌 SillyTavern character card import (with multiple greetings support) and export to PNG

## 🛠️ Development

This project is developed using [Android Studio](https://developer.android.com/studio).

Technology stack documentation:

- [Kotlin](https://kotlinlang.org/) (Development language)
- [Koin](https://insert-koin.io/) (Dependency Injection)
- [Jetpack Compose](https://developer.android.com/jetpack/compose) (UI framework)
- [DataStore](https://developer.android.com/topic/libraries/architecture/datastore) (Preference data
  storage)
- [Room](https://developer.android.com/training/data-storage/room) (Database)
- [Coil](https://coil-kt.github.io/coil/) (Image loading)
- [Material 3 Expressive](https://m3.material.io/) (UI design)
- [Navigation 3](https://developer.android.com/guide/navigation/navigation-3) (Navigation)
- [Okhttp](https://square.github.io/okhttp/) (HTTP client)
- [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) (JSON serialization)

### Building from source

```bash
./gradlew assembleGithubRelease   # Release APK
./gradlew assembleGithubDebug     # Debug APK
```

> [!NOTE]
> Unlike upstream, this fork does not use Firebase, so no `google-services.json` is needed to build
> the app.

## 📄 License

This project is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0), same as RikkaHub.
