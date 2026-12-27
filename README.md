**English** | [中文](./README.zh.md)

<div align="center">

<!-- Huntly Logo & Title -->
<img src="app/extension/public/favicon-128x128.png" alt="Huntly" width="120" />

# Huntly

**Your Personal AI-Powered Information Hub**

Self-hosted information hub with a powerful browser extension that captures, processes, and organizes web content using AI — turning your browsing into actionable knowledge.

<!-- Badges -->
[![GitHub stars](https://img.shields.io/github/stars/lcomplete/huntly?style=flat-square)](https://github.com/lcomplete/huntly/stargazers)
[![GitHub license](https://img.shields.io/github/license/lcomplete/huntly?style=flat-square)](https://github.com/lcomplete/huntly/blob/main/LICENSE)
[![Docker Pulls](https://img.shields.io/docker/pulls/lcomplete/huntly?style=flat-square)](https://hub.docker.com/r/lcomplete/huntly)
[![DeepWiki](https://img.shields.io/badge/DeepWiki-lcomplete%2Fhuntly-blue?style=flat-square&logo=data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAC/klEQVR4nMSXz0tUURTHP+fe9+bNvBnTMRudhIoWtWgRtGoRBK2C/oAg2rUuiGpZy4L+hyC6bdu2TYto4aJFSFAQlRq5yKwZHfPNvPvj3BYzjjo/3ryZFvfAg8c793zP955z7r0PiijvdHd8FMrDVuD8RV5wLI9IPgRO9nS8e1d+wWGok1hOiHhWvkfO7wC72vrOlvMF5EPlr93dN4Z//XE5Dxj5v37AB8B/5r+6OoqCkGrzot4kvjMwQXOitR3V7qdl5AIBkP9I6kEkCvLj6/vO1kuLKhfzoblG+c2t7+33Z4pทDy9zqXOm5MLGHLf0Nff/WBTM7hnOw0HAfmi0I2xPY+EiC49ptvzPfFl79dfuP4j6VZsV9LXDK05Y4E0X3MjapuO6XFB0e5EIQ+GRWK07HuvuLLbp0Z3e+6Q9UXbnDVAT5A3pJYLYBKiT0EthbZJ1nv2ptvNXP9f7V/0kVW6rEq8F4z0NDK2l3fvt+oJPLQ4vGTe6FDypPxhgJuI3GEh4xzzWVFf5WPL2mG7xgpCRG0WaFVXJQnGqhxYU5cD1w/uZHpqVGvqbIQ4IWP/5h5WBBa1v9E2KQ4MhMD29NnNp/OeS1F44F3xz/UjTuIAEXhEHGfnCsS0KxCqXx0a0/MYjPn/SDRkLPpAQ8j8OD8L0+7XwC0Y/SXMEaLGp8nKCsN9tFllZBzgKDoYl3A2opVLOhON4Q0yMRhC0gC8gIIEQxsgnT/BDBVAI8c0PGz/HUe3CMR4IYJzGPL3J5D2DFDqg7TaXQBhYRQRTACHFE1HJLdHXx2WOFbzBhSoJxjERYCxl4E9RguNm7Ef/0M+rPsxc/1vynI4IfS76gVCNORbzR+E1BBEQS8Kg89BoF49OtfD4FFGBERHhJcTl1NB5i8m0fXp3q+7z+PKN8DL/r7OmjE8DYZWKYwYj6r3aNNQMJL6mLlX49p0VFrJ3nLsN4E7ER7G6PKNG04ApWsX+CNa3ftJsj+/ufA/+Q9KJjqMfxJPj1PkZ/B7N4j6QAAAABJRU5ErkJggg==)](https://deepwiki.com/lcomplete/huntly)

🤖 **AI-Powered** · 🔒 **100% Self-Hosted** · 🚀 **Multi-Platform**

[Website](https://huntly.codelc.com) · [Documentation](https://huntly.codelc.com/docs) · [Download](https://huntly.codelc.com/download)

</div>

## Features

> [!TIP]
> Recommend using Docker with automatic updates (such as Watchtower) to stay on the latest version.

| Feature | Description |
|---------|-------------|
| 🤖 **AI Content Processing** | Leverage AI for summarization, translation, browser extension chat, and intelligent content analysis with custom shortcuts |
| 🔌 **MCP** | Connect an AI assistant to your Huntly home URL over Streamable HTTP and approve read-only access with OAuth. |
| 📚 **Web Archiving** | Automatically save and archive web pages with content extraction using Defuddle and Mozilla Readability |
| 📡 **RSS Feed Management** | Centralize all your RSS feeds with intelligent categorization, OPML import/export, and full-text search |
| 🔍 **Powerful Full-Text Search** | Apache Lucene with IK Analyzer for Chinese text tokenization, boolean operators, and fuzzy search |
| 🐦 **Social Media Integration** | Special handling for Twitter/X with automatic tweet thread reconstruction and media preservation |
| ⭐ **GitHub Integration** | Sync and organize your GitHub stars with repository metadata and README extraction |
| 🔒 **Privacy & Self-Hosting** | 100% self-hosted with SQLite database, Docker deployment, and complete data ownership |
| 💻 **Multi-Platform Support** | Web app, Chrome extension (Manifest V3), and desktop apps (Tauri) |

## Roadmap

- [x] Export all saved content to Markdown
- [x] Flexible Organization: Collections
- [x] Enhanced extension with standalone AI processing (no server required)
- [ ] Built-in browser extension chat with page context, attachments, and AI shortcuts

## Screenshot

![screenshot-home](static/images/screenshot-home.png)

![screenshot-feeds](static/images/screenshot-feeds.png)

![screenshot-library](static/images/screenshot-library.png)

![extension_shortcuts](static/images/extension_shortcuts.png)

## Getting Started

### Step 1: Install the Browser Extension

The browser extension is essential for automatically saving web pages and Twitter content.

**Chrome:**
- Install from [Chrome Web Store](https://chrome.google.com/webstore/detail/huntly/cphlcmmpbdkadofgcedjgfblmiklbokm)

### Step 2: Run the Server

Choose one of the following methods to run the Huntly server:

#### Option A: Docker Compose (Recommended)

Create a `docker-compose.yml` file:

```yaml
version: '3.8'

services:
  huntly:
    image: lcomplete/huntly
    container_name: huntly
    restart: always
    ports:
      - "8088:80"
    volumes:
      - ~/data/huntly:/data
    labels:
      - "com.centurylinklabs.watchtower.enable=true"
```

It's recommended to use [Watchtower](https://containrrr.dev/watchtower/) for automatic updates to get the latest features.  

Then run:

```sh
docker-compose up -d
```

#### Option B: Desktop Client

Download the installation package for your operating system from [Releases](https://github.com/lcomplete/huntly/releases) and run it after installation.

If you encounter the error message `"Huntly.app" is damaged and can't be opened` on macOS, run:

```sh
sudo xattr -r -d com.apple.quarantine /YOUR_PATH/Huntly.app
```

See the [Run the Server wiki](https://github.com/lcomplete/huntly/wiki/Run-the-Server) for more options.

### Step 3: Configure Extension & Login

1. Click the Huntly extension icon and set the server address. For remote access, it is highly recommended to use HTTPS for privacy.
2. Open the Huntly website for the first time to register an administrator user
3. After registration, you will be automatically logged in, and the extension will sending only relevant browsing data (such as saved pages and tweets) to the server.

**Enjoy it!**

### Updates and release notes

Under **Settings → About Huntly**, check GitHub for stable releases of Huntly and the browser extension separately. After a server upgrade, the settings icon shows a dot until you visit About Huntly. Older extensions may require you to enter their installed version to compare.

When preparing a release, add its version, date and English and Chinese summaries to the top of the corresponding list in [releaseNotes.json](app/client/src/pages/settings/releaseNotes.json) before tagging. This keeps the history available offline and lets older sites load new notes from the release tag.

### Connect an AI assistant

**Copy a prompt from Settings → Huntly AI → AI Access** or send the `/ai` link with your question. For example, “`http://localhost:8088/ai` Which of my recent saves are worth reading?” This public guide includes the connection steps in the HTML. It requires no login and contains no private data. Keep the host and port you use to sign in to Huntly.

Desktop assistants can use the HTTP API directly or run `python3 scripts/huntly-reader.py <guide-url>` in a trusted checkout (Python 3 and curl). Neither requires MCP setup or an embedded browser login. On first access, assistants with permission to open local URLs can launch the approval page in your default browser. Verify the matching code and approve. If [Antigravity](https://antigravity.google/docs/browser/) only returns a link, Shift-click it to open the system browser.

The approval link expires in 10 minutes. The client can read collections, saved and archived pages, starred items and Read Later for 90 days. The local script keeps a dedicated cookie jar per origin in `~/.local/state/huntly` (respects `XDG_STATE_HOME`). The assistant fetches folder names and counts first. Lists default to 20 compact items. Filter by date added with `start_date` and `end_date`, pass `next_offset` as `offset` only when needed, and fetch individual articles by ID. Prefer HTTPS and use plain HTTP only on a trusted network.

**Native MCP clients** can use the Huntly home URL as a Streamable HTTP server. Use `http://localhost:8088/` on the same computer or HTTPS across devices. In Codex CLI, run `codex mcp add huntly --url http://localhost:8088/`. If sign-in does not start automatically, run `codex mcp login huntly`.

Native MCP OAuth covers the entire knowledge base. Review the callback address and approve read-only access in Huntly. The client stores the connection and can renew it. Under **Settings → Huntly AI → AI Access → Authorized apps**, revoke individual connections or all apps for your account. Legacy manual tokens are managed separately. Keep tokens and passwords out of chat.

For bookmarks, Huntly asks the assistant to inspect the collection tree with `list_collections`, identify the intended folder from context, and fetch it by ID with `list_collection_content`. Read Later is a separate source. Sources are combined only on request. Assistants should cite the original URL. Only single-item details also include the Huntly reading link.

Use HTTPS outside loopback. Behind a trusted reverse proxy, preserve the public host and scheme. If using `SERVER_FORWARD_HEADERS_STRATEGY=framework`, have the proxy overwrite forwarded headers and restrict direct access to the server. Clients may also use `/api/mcp` as a separate endpoint. Existing SSE clients can keep using `/api/mcp/sse`.

## Contributing

Contributions are welcome.

- Check existing issues and pull requests before starting to avoid duplicate work.
- Open an issue or discussion first for larger changes so the approach can be aligned.
- Keep pull requests focused and include a clear description, test notes, or screenshots when relevant.
- Update related documentation and tests when your change affects behavior or user workflows.

## Become a Sponsor

If you find Huntly helpful, please consider supporting its development!

[![Sponsor](https://img.shields.io/badge/Sponsor-Click%20Here-ff69b4)](https://github.com/sponsors/lcomplete)


<p align="center">
	<img height="360" src="static/images/wechat.JPG" />
	<img height="360" src="static/images/zfb.JPG" />
</p>

### Sponsors

Thank you to all our sponsors for your generous support!

<table>
  <tr>
    <td align="center"><a href="https://www.augmentcode.com/">augment code</a></td>
    <td align="center"><a href="https://www.jetbrains.com/">jetbrains</a></td>
    <td align="center"><a href="https://taresky.com/">TARESKY</a></td>
    <td align="center"><a href="https://x.com/Db9el25LULCBrcn">抹茶</a></td>
    <td align="center"><a href="https://github.com/jtsang4">jtsang4</a></td>
  </tr>
</table>

---

<div align="center">

✨ Special Thanks To ✨

<a href="https://www.augmentcode.com/">
  <img src="static/images/sponsor/augment.png" alt="Augment Code" height="100" />
</a>

**[Augment Code](https://www.augmentcode.com/)** - Better Context. Better Agent. Better Code.

</div>
