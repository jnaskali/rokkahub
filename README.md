<div align="center">
  <img src="docs/icon.png" alt="App Icon" width="100" />
  <h1>RokkaHub</h1>
  <a href="https://github.com/rikkahub/rikkahub/releases"><img src="https://img.shields.io/github/v/release/rikkahub/rikkahub?label=upstream&color=%2357B9FF" alt="upstream version tag"/></a>
  <a href="releases"><img src="https://img.shields.io/github/v/release/jnaskali/rokkahub" alt="version tag"/></a>
  <a href="https://github.com/jnaskali/rokkahub/actions/workflows/daily-build.yml"><img src="https://img.shields.io/github/actions/workflow/status/jnaskali/rokkahub/daily-build.yml" alt="build status"/></a>
  <a href="https://github.com/jnaskali/rokkahub/releases"><img src="https://img.shields.io/github/downloads/jnaskali/rokkahub/total" alt="download counter"/></a>

A personal fork of [RikkaHub](https://github.com/rikkahub/rikkahub) — a native Android LLM chat
  client that supports different LLM providers — with small extras, and without tracking, analytics
  or sponsor content.

</div>

## 🌿 About this fork

Rokka is a downstream fork of [RikkaHub](https://github.com/rikkahub/rikkahub). I plan to merge upstream changes regularly
and only add a small set of features on top, keeping downstream customizations simple, isolated, and easy to merge.

> [!NOTE]
> ["Rikka Rokassa"](https://en.wiktionary.org/wiki/rikka_rokassa)
> IPA: /ˈrikːɑ ˈrokɑsːɑ/ — (Finnish, idiomatic) an insignificant detail, just one thing among many

Design informed by [rikkaST](https://github.com/yufanx79-gif/rikkaST), [rikkahub-plus](https://github.com/heikeyangle-code/rikkahub-plus) and [rikkahub-sillytavern-android](https://github.com/MiaoWuNYA/rikkahub-sillytavern-android) The full list of differences to upstream is tracked in [CUSTOMIZATIONS.md](CUSTOMIZATIONS.md). Additions and
removals are listed below.

### Additional features

- 💌 **SillyTavern Multiple Greetings** — importing a SillyTavern character card picks up every
  greeting (`first_mes` plus `alternate_greetings`), so a new conversation starts with any of the
  card's opening messages and you can switch between them like regenerated replies. The greetings can be edited, reordered and added on the assistant's prompt page. The import also folds the card's example dialogue and extra instructions into the system prompt, uses a PNG card as the assistant's avatar, and accepts V1 cards (flat JSON without a `spec`).
- 💵 **Token cost** — shows per-message costs and daily totals in the chat list for pay-as-you-go
  AI providers (default off, enable in UI Preferences). Fetches prices automatically for OpenRouter,
  NanoGPT and TensorX.
- ✒️ **Italic and strikethrough colors** — "Emphasize Italic Text" and "Red Strikethrough Text" switches under UI
  Preferences make `*italic*` and `~~strikethrough~~` text stand out in chat messages, reasoning and tool
  details (default off).
- 📖 **Lorebook AutoSuggestions** — The wand button in the Edit Lorebook screen sends a chat's history and the lorebook's current entries to an AI model you pick, then lists the entries it suggests adding or updating. Review, edit and import them one by one or all at once.
- 🧠 **Delete and reset memory** — A button at the bottom of Manage Memory deletes every memory of the store, allowing you to have Dreaming read all your chats again..
- ⌨️ **Commands whitelist** (in testing) — Allow list for shell commands that can be run without user confirmation.
- 🔁 **Workflows** (in testing) — Run automated workflow prompts at set times or when entering/leaving a location. Receive the results with audible notifications. The AI can manage them too: turn on the Workflows local tool on the assistant and ask it to create, edit, delete or run workflows for you; each change asks for your confirmation.
- 🔒 **Removed tracking, telemetry and sponsorship features** — Firebase Analytics and Crashlytics are gone—on-device crash handler and the in-app Request Logs are unchanged. Affiliate providers and all phone-home features removed (includes update checker). Watermarks removed from export files. HTTP request headers (which carry API keys) are logged to logcat in debug builds only.
- **Fixes** — Added translations, Manage Lorebooks button opens to the right tab, titles, memories and suggestions use chat language instead of the locale

### Included Features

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
- 💌 SillyTavern character card import (with multiple greetings support)

## Development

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

> [!NOTE]
> Unlike upstream, this fork does not use Firebase, so no `google-services.json` is needed to build
> the app (`./gradlew assembleGithubRelease`).

## Installation

RokkaHub is distributed as signed APKs on the [releases page](https://github.com/jnaskali/rokkahub/releases)
and needs Android 8.0 or newer.

### Recommended: Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) is an open-source app that installs apps directly
from their GitHub releases and keeps them up to date: no store account, no APK mirror, and you get
the latest RokkaHub whenever a new release is published.

1. Install Obtainium from its [releases page](https://github.com/ImranR98/Obtainium/releases) or from
   F-Droid.
2. Tap **Add app**, keep **GitHub** as the source and enter `https://github.com/jnaskali/rokkahub`.
3. Obtainium picks the APK from the latest release; tap **Install** and confirm the prompts.

Obtainium then checks for new releases in the background and offers the update. It follows the stable
releases; the nightly pre-release is not tracked by default.

### Manual download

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

## How to Use

* **Download** & Install the app (instructions above)

* **Register** with an online AI Provider, such as NanoGPT (5% discount with referral: https://nano-gpt.com/r/4FzfNdDy if you want to support me) or TensorX.

* **Add funds** for Pay-As-You-Go or a Subscription (e.g. 11€/m for NanoGPT) with your chosen provider.
  Alternatively, use a free provider with OpenRouter (be aware that your chat contents will be utilized with free models).

* **Configure** a new OpenAI Provider in RokkaHub and enter the Base Url (e.g. https://nano-gpt.com/api/v1) and your personal apikey from the AI provider.
  
  * Optional: Set additional privacy settings like <abbr title="Zero Data Retention - no logging of chat content">ZDR</a> in the AI provider website settings.

* Select the models you wish to use (e.g. [TEE/qwen4-35b-a3b-uncensored ](https://nano-gpt.com/models/text/TEE/qwen4-35b-a3b-uncensored)for a cheap, capable and unrestricted model with <abbr title="Zero Data Retention - no logging of chat content">ZDR</a> privacy)  

* Chat away!

## License

This project is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0), same as RikkaHub.
