# File Distributor Telegram Bot

A lightweight Java Telegram media-sharing bot backed by SQLite, featuring per-user media quotas, Telegram Stars payments, link-based sharing, and automatic message deletion.

## Features

- **Media Delivery:** Fetch random media (`/random`, up to 10 items) or a single item (`/single`) from a configured storage channel.
- **Shareable Links:** Generate single-post (`/genlink`) and range-based (`/batch`) deep links (`?start=<code>`).
- **Auto-Delete:** Delivered media is automatically deleted from user chats after 5 minutes.
- **Quota & Telegram Stars (`XTR`):** Tracks per-user usage in SQLite (`fileshare.db`) with a default limit of 20 items, extendable by +20 via a 1-Star in-app invoice.
- **Live Channel Sync:** Automatically indexes new posts added to the storage channel.

## Commands

| Command | Description |
| :--- | :--- |
| `/start` | Check bot status or redeem a shared media link (`/start <code>`) |
| `/single` | Receive 1 random post from the storage channel |
| `/random` | Receive up to 10 random posts from the storage channel |
| `/genlink` | Generate a shareable link for a single channel message ID or link |
| `/batch` | Generate a shareable link for a start-to-end range of message IDs |
| `/help` | Show basic bot help |

## Setup & Configuration

1. **Prerequisites:** Java 21+, Maven/Gradle, and a Telegram Bot Token from [@BotFather](https://t.me/BotFather).
2. **Create `config.properties`** in the project root (ignored by Git):
   ```properties
   bot.token=YOUR_BOT_TOKEN
   storage.channel.id=YOUR_CHANNEL_ID
   bot.username=YOUR_BOT_USERNAME