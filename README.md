<p align="center">
  <img src=".github/banner.png" alt="Presto" width="640">
</p>

Presto sends ready-made Telegram messages from **Android Auto** with one tap: "On my way" to mom, "Leaving now" to
a group. No dictation, no phone in hand. Your chats are in the car too, favorites first, to listen to and answer.

> [!NOTE]
> Early version. Get the APK from the [releases](https://github.com/RickyTr99/presto/releases).

## Features

- **Quick messages:** write them on the phone, each with a chat and one of twelve icons, and order them as the
  car's grid. A tap in the car sends it from your own account, not a bot; asking to confirm first is optional.
- **"Choose in the car":** a message without a fixed chat asks "To whom?" when tapped, favorites first.
- **Location:** a quick message can send where the phone is.
- **Chats in the car:** recent chats with their last messages, favorites first. Android Auto reads them aloud and
  takes voice replies; "Quick" answers with one of your messages, and while parked you can type.
- **Reliable sends:** what can't go out without network waits and leaves as soon as there is some, even if the app
  was closed. A history in Settings lists every send.
- **Phone app:** favorite chats in a grid, how many recent chats the car shows, theme color, backup and restore of
  messages and favorites. Presto isn't a Telegram client on the phone: Telegram stays the app for that.
- **Installs itself for Android Auto** and updates itself from the releases (see below).

## Requirements

- Android 10 or later, arm64.
- Android Auto 17 or later, with **Unknown sources** on (see below).
- A Telegram account.

## Installing

Android Auto only shows apps built with the Car App Library when the Play Store installed them, and Presto comes
from GitHub. Presto takes care of that:

1. download the APK from the [latest release](https://github.com/RickyTr99/presto/releases/latest) and install it;
2. open Presto and tap **Activate** on the notice under the title. Android asks once to allow installs from Presto,
   then to update the app: Presto reinstalls itself with the Play Store as its installer, and the notice goes away;
3. in Android Auto's settings, tap **Version** ten times to enable developer settings, then menu ⋮ →
   **Developer settings** → turn on **Unknown sources**.

Updates come the same way, from Settings → **Update**. If **Activate** doesn't work on your phone (some installers
ignore the requested installer), install Presto with [KingInstaller](https://github.com/fcaronte/KingInstaller)
and Shizuku instead.

## How it works

- **Telegram:** [TDLib](https://github.com/tdlib/td), Telegram's own library, through
  [tdl-coroutines](https://github.com/g000sha256/tdl-coroutines). You sign in with your number, code and 2FA
  password; the session stays on the phone, in a database encrypted with a key kept in the Android Keystore. There
  is no server.
- **Car:** the [Android for Cars App Library](https://developer.android.com/training/cars), messaging category: a
  grid of quick messages and Android Auto's own conversation list for the chats.
- **Phone:** Kotlin and Jetpack Compose, Material 3, in the style of
  [DroidNux](https://github.com/RickyTr99/droidnux).
- **Install source:** Presto hands its own APK, or a downloaded update, to Android's package installer with the Play
  Store named as installer, which Android Auto checks.

## Building

Requirements: a full JDK 21 (with `javac`) and the Android SDK.

```sh
git clone https://github.com/RickyTr99/presto.git
cd presto
./gradlew assembleDebug
```

The APK is in `app/build/outputs/apk/debug/`. Only `arm64-v8a` is supported.

Telegram identifies apps with an `api_id` and `api_hash`. Official builds use Presto's; for your own, register an
app on [my.telegram.org](https://my.telegram.org) and put the keys in `local.properties` (never committed):

```properties
telegram.apiId=123456
telegram.apiHash=0123456789abcdef0123456789abcdef
```

Without them the app asks for keys before the phone number.

## Credits

- [TDLib](https://github.com/tdlib/td), Boost Software License 1.0
- [tdl-coroutines](https://github.com/g000sha256/tdl-coroutines), Apache-2.0
- [Android for Cars App Library](https://developer.android.com/jetpack/androidx/releases/car-app) and Jetpack, Apache-2.0
- [Quicksand](https://github.com/andrew-paglinawan/QuicksandFamily) (OFL) in the banner

## License

Presto is licensed under the [GPL-3.0](LICENSE).
