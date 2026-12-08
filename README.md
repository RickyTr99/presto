<p align="center">
  <img src=".github/presto-banner.png" alt="Presto" width="640">
</p>

<p align="center">
  Ready-made Telegram messages, one tap away in Android Auto.
</p>

Presto puts your own Telegram messages on the Android Auto screen: "On my way" to a family member, "Leaving now"
to a group. One tap sends them from your account, without dictating or picking up the phone.

> [!NOTE]
> Presto is in early development. Download it from the [releases](https://github.com/RickyTr99/presto/releases).

## Features

- **Quick messages**: write them on the phone, pick a chat and an icon, and arrange the grid shown in the car.
  Optional confirmation before sending.
- **Choose in the car**: messages without a fixed chat ask for the recipient when tapped.
- **Location**: send where you are as a quick message.
- **Chats in the car**: recent chats, favorites first, with Android Auto's read-aloud and voice replies. While
  parked you can also type.
- **Reliable sending**: messages sent without a connection go out as soon as it comes back. Every send is kept in
  a history.
- **Backup and restore** of messages and favorites.
- **Self-updating** from GitHub releases.

Presto is not a Telegram client: on the phone it only manages what the car shows.

## Requirements

- Android 10 or later (arm64)
- Android Auto 17 or later
- A Telegram account

## Installation

1. Download the APK from the [latest release](https://github.com/RickyTr99/presto/releases/latest) and install it.
2. Open Presto and tap **Activate**, then allow the installation when Android asks.

Presto then appears in Android Auto. Updates are installed from **Settings → Update**.

<details>
<summary>Why the Activate step?</summary>

Android Auto only shows Car App Library apps installed from the Play Store. **Activate** reinstalls Presto through
Android's package installer with the Play Store set as its installer, so Android Auto accepts it. If this doesn't
work on your device, install Presto with [KingInstaller](https://github.com/fcaronte/KingInstaller) instead.
</details>

## How it works

- **Telegram**: [TDLib](https://github.com/tdlib/td) via
  [tdl-coroutines](https://github.com/g000sha256/tdl-coroutines). You sign in with your own account; the session
  stays on the phone in an encrypted database, with the key protected by the Android Keystore. There is no server.
- **Car**: [Android for Cars App Library](https://developer.android.com/training/cars), messaging category.
- **Phone**: Kotlin, Jetpack Compose and Material 3.

## Building

Requires JDK 21 and the Android SDK.

```sh
git clone https://github.com/RickyTr99/presto.git
cd presto
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/` (`arm64-v8a` only).

Telegram clients need an `api_id` and `api_hash`. Register your own on [my.telegram.org](https://my.telegram.org)
and add them to `local.properties`:

```properties
telegram.apiId=123456
telegram.apiHash=0123456789abcdef0123456789abcdef
```

Without them, the app asks for keys at sign-in.

## Credits

- [TDLib](https://github.com/tdlib/td) (BSL-1.0)
- [tdl-coroutines](https://github.com/g000sha256/tdl-coroutines) (Apache-2.0)
- [Android for Cars App Library](https://developer.android.com/jetpack/androidx/releases/car-app) and Jetpack (Apache-2.0)
- [Outfit](https://github.com/Outfitio/Outfit-Fonts) (OFL), used in the banner

## License

[GPL-3.0](LICENSE)
