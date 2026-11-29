# ClientChatPlus

**ClientChatPlus** is a lightweight, client-side chat overhaul for **Minecraft 26.3, Minecraft 1.21.11, Minecraft 1.21.1, and Minecraft 1.20.1** providing Discord-style formatting, rich media embeds, smooth animations, and chat history tools in a universal JAR for **Fabric** and **NeoForge (and Forge if 1.20.1)**.

---

## Features

### Smooth Animations & Modern Layout
* **Frame-Rate-Independent Slide & Push:** Incoming messages glide smoothly from the bottom using monotonic nanosecond timing.
* **Infinite Scrollback & Unread Indicator:** Scroll freely through chat history; a **`↓ New Messages`** jump pill tracks incoming messages while scrolled up.
* **Customizable Scale, Offset & Fade Duration:** Adjust chat scale, X/Y screen margins, line spacing, message spacing, and idle fade-out duration.

### Rich Text, Mentions & DiscordSRV Support
* **Full Markdown & MiniMessage:** Supports standard Markdown headings, blockquotes, lists, styling, inline code, links, and optional Kyori Adventure MiniMessage tags.
* **@Mention Highlighting & Pings:** Highlights username, `@everyone`, or `@here` mentions with an amber tint, accent bar, and optional ping sound.
* **Syntax-Highlighted Codeblocks:** Renders fenced codeblocks with language headers and a **`Copy`** button, including automatic merging for multi-line **DiscordSRV** bridged codeblocks.
* **Multi-Line Chat Input:** Press **`Shift + Enter`** to compose multi-line messages.

### Direct Uploads, GIF Picker & Media Playback
* **Direct File Uploads (`📎`):** Upload local files via your OS file dialog to **Catbox.moe** or **Litterbox**, automatically sending the CDN link.
* **In-Game Tenor & Klipy GIF Picker (`GIF`):** Browse live GIFs across **Tenor** and **Klipy** in a 3x3 animated grid above the chat bar.
* **Click-to-Expand Media Lightbox:** Expand images, GIFs, or videos into a centered fullscreen viewer (`Esc` or click outside to close).
* **Inline Images, GIFs & Video Playback:** Renders images inline, displays website hover cards and file previews, and plays `.mp4`, `.mov`, `.webm`, or `.mkv` files using **VLC (`libVLC`)**, **WaterMedia**, or a compact attachment card.

### Chat Management & Persistence
* **Compact Responsive Toolbar:** Cycles through filter views (**`All`**, **`★ Bookmarks`**, **`@ Mentions`**), provides icon actions (**`📤`**, **`📥`**, **`📎`**, **`GIF`**), and wraps automatically on narrow resolutions.
* **Dual Search Modes & Hover Actions:** Filter chat by text (`Ctrl + F`) or username, and hover over messages to **Bookmark (`★`)**, **Copy (`📋`)**, **Save (`💾`)**, or **Delete (`✕`)**.
* **Persistence:** Export/import bookmarks and optionally save daily logs to `clientchatplus/logs/YYYY-MM-DD.txt`.

---

## Requirements & Optional Integrations

| Dependency | Loader | Required? | Notes |
| :--- | :--- | :--- | :--- |
| **Minecraft 26.3** | Fabric / NeoForge | **Required** | Single universal JAR |
| **Java 25** | Both | **Required** | Built for Java 25 |
| **Yet Another Config Lib (YACL)** | Fabric / NeoForge | **Required** | Powers in-game settings screen |
| **Fabric API** | Fabric | **Required** (Fabric) | Standard Fabric hooks |
| **Mod Menu** | Fabric | Optional | Access config screen from Mods list |
| **VLC Media Player** | System App | Optional | Enables native `libVLC` video playback |
| **WaterMedia** | Fabric / NeoForge | Optional | Secondary fallback for video playback |

---

## Installation & Configuration

1. Install **Fabric Loader** or **NeoForge** for **Minecraft 26.3**.
2. Place **Yet Another Config Lib (YACL)** and **`ClientChatPlus-<version>.jar`** into your `mods/` folder.
3. *(Optional)* Install **VLC Media Player** or **WaterMedia** for video playback.
4. Open configuration via **Mod Menu** (Fabric) or the **Mods** screen (NeoForge) to customize layout, formatting, media options, and upload hosts.

---

## Building from Source

```bash
git clone https://github.com/lammy12k/ClientChatPlus
cd ClientChatPlus
./gradlew clean build shadowJar
```
The universal cross-loader JAR is generated at `build/libs/ClientChatPlus-<version>.jar`.

---

## License

This project is licensed under the terms of the `LICENSE` file included in this repository.
