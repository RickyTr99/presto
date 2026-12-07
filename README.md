# Presto

A Telegram client for **Android Auto**. Ready-made messages go with one tap ("On my way" to mom, "Leaving now" to a
group), and your chats are there too, favorites first: listen to them and reply by voice.

> [!WARNING]
> Early development: nothing to install yet.

## How it works

- On the **phone**: link your Telegram account (number, code, 2FA password if you have one), write your quick
  messages and pick who gets each one, or let the car ask. Star your favorite chats. The Chats tab is a plain
  client: read, write, dictate.
- In the **car**: two tabs. *Messages* is a grid of buttons: a tap sends the message, from your own account
  (asking to confirm first is optional); a message without a fixed chat asks "To whom?", favorites first.
  *Chats* lists your conversations, favorites first: Android Auto reads them aloud and takes your reply by voice;
  parked, you can also type. Notifications of incoming messages for the car are optional (Telegram's own app
  notifies too).

Presto talks to Telegram with [TDLib](https://github.com/tdlib/td), Telegram's own library. There is no server: your
session stays on the phone.

## Installing on Android Auto

Presto is distributed as an APK from the GitHub releases, not from the Play Store (it uses Android Auto's templated
messaging, still in beta, which the Play Store doesn't take yet). Android Auto only shows apps from the Play Store
unless you turn on **Unknown sources**:

1. Android Auto settings → tap **Version** ten times to enable developer settings;
2. menu ⋮ → **Developer settings** → turn on **Unknown sources**.

## Building

A full JDK 21 (with `javac`) and the Android SDK; then `./gradlew assembleDebug`.

Telegram identifies apps with an `api_id` and `api_hash`. Official builds use Presto's; to build your own, register
an app on [my.telegram.org](https://my.telegram.org) and put the keys in `local.properties` (never committed):

```properties
telegram.apiId=123456
telegram.apiHash=0123456789abcdef0123456789abcdef
```

Without them the app asks for keys before the phone number.

## License

[GPL-3.0](LICENSE). TDLib is under the Boost Software License 1.0; Presto uses it through
[tdl-coroutines](https://github.com/g000sha256/tdl-coroutines) (Apache-2.0).
