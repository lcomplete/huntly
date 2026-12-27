**中文** | [English](./README.md)

<div align="center">

<!-- Huntly Logo & Title -->
<img src="app/extension/public/favicon-128x128.png" alt="Huntly" width="120" />

# Huntly

**您的个人 AI 驱动信息中心**

自托管信息中心，配备强大的浏览器扩展，可使用 AI 捕获、处理和组织网页内容——将您的浏览转化为可操作的知识。

<!-- Badges -->
[![GitHub stars](https://img.shields.io/github/stars/lcomplete/huntly?style=flat-square)](https://github.com/lcomplete/huntly/stargazers)
[![GitHub license](https://img.shields.io/github/license/lcomplete/huntly?style=flat-square)](https://github.com/lcomplete/huntly/blob/main/LICENSE)
[![Docker Pulls](https://img.shields.io/docker/pulls/lcomplete/huntly?style=flat-square)](https://hub.docker.com/r/lcomplete/huntly)
[![DeepWiki](https://img.shields.io/badge/DeepWiki-lcomplete%2Fhuntly-blue?style=flat-square&logo=data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAACAAAAAgCAYAAABzenr0AAAC/klEQVR4nMSXz0tUURTHP+fe9+bNvBnTMRudhIoWtWgRtGoRBK2C/oAg2rUuiGpZy4L+hyC6bdu2TYto4aJFSFAQlRq5yKwZHfPNvPvj3BYzjjo/3ryZFvfAg8c793zP955z7r0PiijvdHd8FMrDVuD8RV5wLI9IPgRO9nS8e1d+wWGok1hOiHhWvkfO7wC72vrOlvMF5EPlr93dN4Z//XE5Dxj5v37AB8B/5r+6OoqCkGrzot4kvjMwQXOitR3V7qdl5AIBkP9I6kEkCvLj6/vO1kuLKhfzoblG+c2t7+33Z4pทDy9zqXOm5MLGHLf0Nff/WBTM7hnOw0HAfmi0I2xPY+EiC49ptvzPfFl79dfuP4j6VZsV9LXDK05Y4E0X3MjapuO6XFB0e5EIQ+GRWK07HuvuLLbp0Z3e+6Q9UXbnDVAT5A3pJYLYBKiT0EthbZJ1nv2ptvNXP9f7V/0kVW6rEq8F4z0NDK2l3fvt+oJPLQ4vGTe6FDypPxhgJuI3GEh4xzzWVFf5WPL2mG7xgpCRG0WaFVXJQnGqhxYU5cD1w/uZHpqVGvqbIQ4IWP/5h5WBBa1v9E2KQ4MhMD29NnNp/OeS1F44F3xz/UjTuIAEXhEHGfnCsS0KxCqXx0a0/MYjPn/SDRkLPpAQ8j8OD8L0+7XwC0Y/SXMEaLGp8nKCsN9tFllZBzgKDoYl3A2opVLOhON4Q0yMRhC0gC8gIIEQxsgnT/BDBVAI8c0PGz/HUe3CMR4IYJzGPL3J5D2DFDqg7TaXQBhYRQRTACHFE1HJLdHXx2WOFbzBhSoJxjERYCxl4E9RguNm7Ef/0M+rPsxc/1vynI4IfS76gVCNORbzR+E1BBEQS8Kg89BoF49OtfD4FFGBERHhJcTl1NB5i8m0fXp3q+7z+PKN8DL/r7OmjE8DYZWKYwYj6r3aNNQMJL6mLlX49p0VFrJ3nLsN4E7ER7G6PKNG04ApWsX+CNa3ftJsj+/ufA/+Q9KJjqMfxJPj1PkZ/B7N4j6QAAAABJRU5ErkJggg==)](https://deepwiki.com/lcomplete/huntly)

🤖 **AI 驱动** · 🔒 **100% 自托管** · 🚀 **多平台支持**

[官网](https://huntly.codelc.com) · [文档](https://huntly.codelc.com/docs) · [下载](https://huntly.codelc.com/download)

</div>

## 功能特性

> [!TIP]
> 推荐使用 Docker 配合自动更新（如 Watchtower）以保持最新版本。

| 功能 | 描述 |
|---------|-------------|
| 🤖 **AI 内容处理** | 利用 AI 进行摘要、翻译、浏览器扩展内聊天和智能内容分析，支持自定义快捷指令 |
| 🔌 **MCP** | AI 助手可以通过 Streamable HTTP 连接 Huntly 首页地址，在 Huntly 中通过 OAuth 确认只读授权。 |
| 📚 **网页归档** | 使用 Defuddle 和 Mozilla Readability 自动保存和归档网页，提取正文内容 |
| 📡 **RSS 订阅管理** | 集中管理所有 RSS 订阅，支持智能分类、OPML 导入/导出和全文搜索 |
| 🔍 **强大的全文搜索** | Apache Lucene 搜索引擎，IK 分词器支持中文分词，布尔运算符和模糊搜索 |
| 🐦 **社交媒体集成** | 特殊处理 Twitter/X 内容，自动重建推文线程并保存媒体 |
| ⭐ **GitHub 集成** | 同步和组织您的 GitHub stars，提取仓库元数据和 README |
| 🔒 **隐私与自托管** | 100% 自托管，SQLite 数据库，Docker 部署，完全掌控您的数据 |
| 💻 **多平台支持** | Web 应用、Chrome 扩展(Manifest V3)和桌面应用(Tauri) |

## 路线图

- [x] 将所有保存的内容导出为 Markdown
- [x] 灵活的组织方式：收藏夹
- [x] 增强扩展功能，支持独立 AI 处理(无需服务器)
- [ ] 浏览器扩展内置聊天功能，支持页面上下文、附件和 AI 快捷指令

## 系统截图

![screenshot-home](static/images/screenshot-home.png)

![screenshot-feeds](static/images/screenshot-feeds.png)

![screenshot-library](static/images/screenshot-library.png)

![extension_shortcuts](static/images/extension_shortcuts.png)

## 快速开始

### 步骤 1：安装浏览器扩展

浏览器扩展是自动保存网页和 Twitter 内容的必备工具。

**Chrome：**
- 从 [Chrome 应用商店](https://chrome.google.com/webstore/detail/huntly/cphlcmmpbdkadofgcedjgfblmiklbokm) 安装

### 步骤 2：运行服务端

选择以下方法之一运行 Huntly 服务端：

#### 方式 A：Docker Compose（推荐）

创建 `docker-compose.yml` 文件：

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

建议使用 [Watchtower](https://containrrr.dev/watchtower/) 进行自动更新以获取最新功能。

然后运行：

```sh
docker-compose up -d
```

#### 方式 B：桌面客户端

从 [Releases](https://github.com/lcomplete/huntly/releases) 下载适合您操作系统的安装包，安装后运行即可。

如果在 macOS 上遇到 `"Huntly.app" is damaged and can't be opened` 错误消息，请运行：

```sh
sudo xattr -r -d com.apple.quarantine /YOUR_PATH/Huntly.app
```

查看 [运行服务端 wiki](https://github.com/lcomplete/huntly/wiki/Run-the-Server) 了解更多选项。

### 步骤 3：配置扩展并登录

1. 点击 Huntly 扩展图标并设置服务器地址。对于远程访问，强烈建议使用 HTTPS 以保护隐私。
2. 首次打开 Huntly 网站时注册一个管理员用户
3. 注册后，您将自动登录，扩展将仅发送相关的浏览数据（如保存的页面和推文）到服务器。

**尽情享受吧！**

### 检查更新与查看更新说明

在**设置 → 关于 Huntly** 中，可分别检查 GitHub 上的主站和浏览器插件正式版。主站升级后，设置图标会显示红点，打开「关于 Huntly」后消失。旧版插件可能需要手动输入已安装的版本号才能比较。

发布新版本时，请在打标签前把版本号、日期和中英文摘要添加到 [releaseNotes.json](app/client/src/pages/settings/releaseNotes.json) 中对应列表的开头。这样用户可离线查看历史说明，旧版网站也能从新标签获取更新说明。

### 连接 AI 助手

**在「设置 → Huntly AI → AI Access」复制提示词**，也可以把 `/ai` 链接和问题一起发给助手。例如「`http://localhost:8088/ai` 最近收藏的文章有哪些值得读？」这个公开说明页无需登录，直接读取 HTML 就能获得接入步骤，不包含私人内容。请保留你登录 Huntly 时使用的主机名和端口。

桌面助手可以直接使用 HTTP 接口，也可以在可信的本地仓库中运行 `python3 scripts/huntly-reader.py <说明页地址>`（需要 Python 3 和 curl）。无需配置 MCP 或登录内置浏览器。首次读取时，支持打开本机链接的助手可用系统默认浏览器打开授权页。核对码匹配后点击允许。如果 [Antigravity](https://antigravity.google/docs/browser/) 只返回链接，可按住 Shift 点击，在系统默认浏览器中打开。

确认链接在 10 分钟内有效。客户端只读授权保留 90 天，范围包括收藏夹、已保存和已归档的页面、星标及稍后阅读。本地脚本将专用 Cookie 按站点保存在 `~/.local/state/huntly`（遵循 `XDG_STATE_HOME`）。助手先获取目录和条目数，再按加入日期（`start_date`、`end_date`）筛选。列表默认每页 20 条简要信息，需要翻页时把返回的 `next_offset` 作为 `offset`，仅按 ID 读取候选正文。请优先使用 HTTPS，仅在可信网络使用明文 HTTP。

**原生 MCP 客户端**也可将 Huntly 首页作为 Streamable HTTP 服务地址。同机可使用 `http://localhost:8088/`，跨设备请使用 HTTPS。例如在 Codex CLI 中运行 `codex mcp add huntly --url http://localhost:8088/`。如果没有自动开始登录，再运行 `codex mcp login huntly`。

原生 MCP 的 OAuth 授权覆盖整个知识库。核对回调地址后确认只读访问，客户端会保存连接并可自动续期。在**设置 → Huntly AI → AI Access → 已授权的应用**中，可逐个或一次撤销当前账户的全部应用授权。旧版手动令牌单独管理。请勿在聊天中发送密码或令牌。

询问书签时，Huntly 会提示 AI 先调用 `list_collections` 查看实际的收藏夹层级，结合上下文判断要查的文件夹，再按 ID 调用 `list_collection_content`。「稍后阅读」是独立来源，只有你要求时才合并查询。助手默认引用原文链接，仅查询单条详情时会额外返回 Huntly 阅读链接。

在本机回环地址以外使用 OAuth 时需要 HTTPS。如果使用可信反向代理，请保留外部主机名和协议。启用 `SERVER_FORWARD_HEADERS_STRATEGY=framework` 时，请让代理覆盖转发头，并限制直接访问后端。客户端还可以单独连接 `/api/mcp`，已有 SSE 客户端可继续使用 `/api/mcp/sse`。

## 参与贡献

欢迎提交贡献。

- 开始之前先查看现有的 issue 和 pull request，避免重复工作。
- 如果是较大的改动，建议先发起 issue 或 discussion，对齐方案后再开始。
- 保持 pull request 聚焦，并在需要时补充清晰的说明、测试信息或截图。
- 当改动影响功能行为或用户使用流程时，请同步更新相关文档和测试。

## 成为赞助者

如果您觉得 Huntly 有帮助，请考虑支持它的开发！

[![Sponsor](https://img.shields.io/badge/Sponsor-Click%20Here-ff69b4)](https://github.com/sponsors/lcomplete)


<p align="center">
	<img height="360" src="static/images/wechat.JPG" />
	<img height="360" src="static/images/zfb.JPG" />
</p>

### 赞助者

感谢所有赞助者的慷慨支持！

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

✨ 特别感谢 ✨

<a href="https://www.augmentcode.com/">
  <img src="static/images/sponsor/augment.png" alt="Augment Code" height="100" />
</a>

**[Augment Code](https://www.augmentcode.com/)** - Better Context. Better Agent. Better Code.

</div>
