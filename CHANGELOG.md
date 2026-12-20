# Changelog

All notable changes to **ClientChatPlus** will be documented in this file.

## [0.1.6-SNAPSHOT] - 2026-12-20

### Fixed
* **Network Protocol Error on Legacy Formatting Codes (`§`):** Parsed standard `§0`-`§r` legacy codes and BungeeCord/DiscordSRV `§x` hex colors into styled runs before Markdown and MiniMessage processing, and added safe fallback handling so server packets containing legacy codes alongside angle brackets (such as `§e<image>`) render in their proper color without disconnecting the client.
* **False JSON Codeblock Detection on URLs & `[Discord] <user>` Prefixes:** Broadened sender prefix matching for `[Discord] <user>` formats and excluded messages containing URLs from un-fenced codeblock auto-promotion so attachments sent alongside text render cleanly without mangling text into a JSON block.
* **Bundled `lwjgl-tinyfd` Natives on Minecraft 26.3 & 26.4:** Packaged `lwjgl-tinyfd` and its cross-platform native libraries into the 26.3 and 26.4 builds so native OS file dialogs for file uploads (`📎`) and bookmark imports (`📥`) work on versions that no longer bundle `tinyfd`, while keeping 1.20.1-1.21.11 conflict-free.

## [0.1.5-SNAPSHOT] - 2026-12-19

### Fixed
* **Missing Spaces in Sender Prefixes & Styled Runs:** Preserved leading and trailing whitespace around Markdown-parsed text runs and broadened sender prefix matching so multi-word rank/name prefixes (such as `Test ARP603 » Hello!`) retain all spaces identically to vanilla chat.
* **Dropped Characters on Multi-Span Line Wrapping:** Sliced remainder text directly by consumed codepoints instead of re-splitting from index zero when a span wraps across lines after a non-zero horizontal offset, preventing long messages from clipping on the right edge.

## [0.1.4-SNAPSHOT] - 2026-12-13

### Added
* **Twemoji & Discord Custom Emoji Support:** Renders `:shortcodes:` (such as `:fire:`, `:+1:`, `:v:`), raw Unicode emojis, and Discord custom emojis (`<:name:id>` and animated `<a:name:id>`) inline with hover tooltips.
* **Inline `:shortcode` Autocomplete:** Typing `:` followed by 2 or more characters opens a live Twemoji suggestion popup above the chat input with `Up`/`Down`, `Tab`, `Enter`, and click completion.
* **Inline Heading Reset (`\r`):** Typing `\r` after an inline heading (`#`, `##`, `###`, `-#`) resets the remaining text on the line back to normal `1.0x` scale.
* **New YACL Configuration Options:** Added toggles for **Render Twemoji & Discord Emojis** and **Emoji Shortcode Autocomplete**.

### Improved
* **Discord-Style Inline Code Pills:** Inline `` `code` `` now renders inside a dark rounded pill box with a border instead of plain gray text.
* **Multi-Line Quote & Bullet Wrapping:** Wrapped continuation lines inside `> ` blockquotes and `- ` bullet lists now stay aligned to the right of the marker without clipping.

### Fixed
* **Combined Markdown & MiniMessage Gradients:** Protected MiniMessage tags (`<gradient:...>`, `<red>`, etc.) before Markdown parsing so bold (`**`), inline code (`` ` ``), dashes, and spaces render cleanly inside gradients.

## [0.1.3-SNAPSHOT] - 2026-11-29

### Added
* **More Support**: **ClientChatPlus** now supports **1.21.11, 1.21.1, and 1.20.1** as well as supports **Forge (for 1.20.1)**.

### Fixed
* **Fixed Block Quotes (`>`) and Bulletin (`-`)**: They now no longer appear before the player name and appear on the message itself.

## [0.1.2-SNAPSHOT] - 2026-11-28

### Added
* **Direct File Uploads (`📎`):** Upload local files via OS file dialog directly to **Catbox.moe** or **Litterbox** with automatic link pasting.
* **In-Game Tenor & Klipy GIF Picker (`GIF`):** Browse or search live GIFs across **Tenor** and **Klipy** in a 3x3 grid above the chat input.
* **Compact Responsive Chat Toolbar:** Redesigned into cycling filter pills, inline search mode switching, compact icon buttons with hover tooltips, and automatic row wrapping.
* **New YACL Configuration Options:** File Upload Host, Auto-Send Uploaded Links, and API keys for Tenor and Klipy.

## [0.1.1-SNAPSHOT] - 2026-11-25

### Added
* **Click-to-Expand Media Lightbox:** Click any inline image, animated GIF, or video frame to open a centered fullscreen viewer with dimmed backdrop, full video playback controls, and `Esc` or click-outside dismissal.
* **@Mention Highlighting & Ping Notifications:**
  * Highlights messages mentioning your username (including self-mentions), `@everyone`, or `@here` with a warm amber tint and left accent bar.
  * Plays a subtle configurable notification sound when pinged.
  * Added a dedicated **`@ Mentions`** filter tab to the top chat toolbar.
* **Markdown Blockquotes (`> `):** Lines starting with `> ` now render with a vertical gray accent bar and indented muted gray text.
* **Dual Search Modes (`🔍 Text` & `👤 User`):**
  * Filter messages by message text or strictly by sender username.
  * Includes a live autocomplete dropdown of online players and recent chat senders with `Tab` completion.
* **New YACL Configuration Options:**
  * **Video Playback Backend:** Choose between `AUTO`, `VLC_ONLY`, `WATERMEDIA_ONLY`, or `DISABLED`.
  * **Idle Chat Fade Duration:** Configure unfocused fade-out time from `1s` to `60s`, or set to `0` (`Never`).
  * **Highlight Mentions** and **Mention Ping Sound** toggles.

### Fixed
* **NeoForge JPMS Module Startup Crash:** Merged service provider files and excluded un-relocated `META-INF/services/uk.co.caprica.*` descriptors from the shaded JAR so NeoForge's `ModuleFinder` loads the universal JAR cleanly.

## [0.1.0-SNAPSHOT] - 2026-11-25

### Added
* **Cross-Loader Single-JAR Architecture:** Unified Fabric and NeoForge support for Minecraft 26.3 in a single universal JAR.
* **Smooth Chat Animations:** Frame-rate-independent slide and push animations using monotonic nanosecond timing.
* **Markdown & MiniMessage Formatting:**
  * Full Markdown support for headings (`#`, `##`, `###`), subtext (`-#`), bullet lists (`-`), bold (`**`), italic (`*`), underline (`__`), strikethrough (`~~`), inline code (`` ` ``), and links (`[label](url)`).
  * Optional Kyori Adventure MiniMessage support (`<red>`, `<gradient>`, etc.).
  * Syntax-highlighted fenced codeblocks (` ```lang ... ``` `) with language headers, one-click `Copy` buttons, and automatic merging for multi-packet DiscordSRV codeblocks.
  * Multi-line chat composition via `Shift + Enter`.
* **Async Media Cache & Previews:**
  * Inline image rendering and animated GIF playback, including automatic resolution for Google Images, Tenor, and Klipy share URLs.
  * Compact `[image]` mode with hover preview popups.
  * Website hover preview cards displaying page title, description, and thumbnail or screenshot.
  * Universal file attachment cards for Discord, GitHub raw, and direct file links, including inline syntax-highlighted code previews and `Copy` buttons for plaintext files.
* **Three-Tier Video Playback (`.mp4`, `.mov`, `.webm`, `.mkv`):**
  * Automatic system VLC (`libVLC` + `vlcj`) detection as the primary playback backend.
  * Optional WaterMedia mod integration as a secondary fallback.
  * Clean fallback to a compact clickable attachment card when neither backend is present.
  * Paused initial state with interactive Play/Pause, timeline scrubber, timestamp display, and volume slider controls.
* **Chat Management & Persistence:**
  * Infinite scrollback with clamped top scrolling and a red `↓ New Messages` jump-to-bottom indicator.
  * Live message filtering via `Ctrl + F` or the top search bar.
  * Hover message actions to Bookmark (`★`), Copy (`📋`), Save to File (`💾`), or Delete (`✕`).
  * Bookmark filtering (`All` / `★ Bookmarks`) with native OS file dialog Export and Import.
  * Optional automatic daily chat logging to `clientchatplus/logs/YYYY-MM-DD.txt`.
* **In-Game Configuration:** Yet Another Config Lib (YACL) settings screen accessible through Mod Menu (Fabric) and the Mods screen (NeoForge).
