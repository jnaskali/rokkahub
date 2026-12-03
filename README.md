<div align="center">
  <img src="docs/icon.png" alt="App Icon" width="100" />
  <h1>RokkaHub</h1>
  <a href="https://github.com/rikkahub/rikkahub/releases"><img src="https://img.shields.io/github/v/release/rikkahub/rikkahub?label=upstream&color=%2357B9FF" alt="upstream version tag"/></a>
  <a href="releases"><img src="https://img.shields.io/github/v/release/jnaskali/rokkahub" alt="version tag"/></a>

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
- 🔒 **Removed tracking, telemetry and sponsorship features** — Firebase Analytics and Crashlytics are gone—on-device crash handler and the in-app Request Logs are unchanged. Affiliate providers and all phone-home features removed (includes update checker). Watermarks removed from export files. HTTP request headers (which carry API keys) are logged to logcat in debug builds only.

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
> Unlike upstream, this fork does not use Firebase, so no `google-services.json` is needed to build the app.

## Installation

APKs are published through GitHub Releases: pushing an `x.y.z` tag creates a release with the signed
`rokkahub-<version>-arm64-v8a.apk` and its mapping file, and the daily build keeps a `nightly`
pre-release with APKs for every ABI. To build the APK yourself:

```bash
./gradlew assembleGithubRelease
```

## License

This project is licensed under the [GNU Affero General Public License v3.0](LICENSE) (AGPL-3.0), same as RikkaHub.
