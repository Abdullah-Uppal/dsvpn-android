<p align="center">
  <img src="docs/icon.png" width="96" alt="">
</p>

<h1 align="center">dsvpn for Android</h1>

<p align="center">
  An unofficial Android client for <a href="https://github.com/jedisct1/dsvpn">dsvpn</a>, the dead simple VPN.<br>
  Run dsvpn on your own server, add its address and key, and tap Connect. No root needed.
</p>

<p align="center">
  <img src="docs/screenshots/disconnected.png" width="19%" alt="Home screen, disconnected">
  <img src="docs/screenshots/connected.png" width="19%" alt="Home screen, connected">
  <img src="docs/screenshots/profile.png" width="19%" alt="Editing a server profile">
  <img src="docs/screenshots/apps.png" width="19%" alt="Choosing which apps use the VPN">
  <img src="docs/screenshots/dark.png" width="19%" alt="Home screen in dark mode">
</p>

## Features

- **Several servers:** save a profile for each one, with its own key.
- **Per-app VPN:** send every app through the VPN, or only the ones you choose for that server.
- **Auto-reconnect:** recovers from network changes and dropped connections, and blocks traffic while it retries.
- **Kill switch:** a shortcut to Android's always-on VPN settings.
- **Keys stay on the phone:** encrypted with the Android Keystore.
- **Material 3 Expressive** design, with light and dark themes.

Requires Android 8.0 or newer. Download the APK from [Releases](https://github.com/Abdullah-Uppal/dsvpn-android/releases).

## Set up

### 1. Start the server

[Build dsvpn](https://github.com/jedisct1/dsvpn#installation) on your server, create a key and run it:

```sh
dd if=/dev/urandom of=vpn.key count=1 bs=32
sudo ./dsvpn server vpn.key auto 1959
```

Allow TCP port 1959 through the server's firewall. If you leave the port out, dsvpn uses 443.

### 2. Add it to the app

1. Open **Profiles**, tap **Add profile**, and enter the server's address and port.
2. Import `vpn.key`, or paste the key as base64 or hex. `base64 < vpn.key` prints it.
3. Tap **Save**, go back and tap **Connect**.

The tunnel IPs already match dsvpn's defaults. If you change them on the server, enter them the other way round in the app: the server's local IP is the app's peer IP.

Anyone with the key can connect to your server, so keep it private.

## Good to know

- **One device per server:** dsvpn serves one client at a time. Run a separate instance for each device.
- **Servers on your local network:** Android 17 asks for permission to reach nearby devices. Tap **Allow**, or the app can't connect.
- **IPv6:** goes through the VPN if the server supports it (dsvpn versions from December 2026 on). Otherwise it's blocked, so it can't leak.
- **DNS:** uses [Quad9](https://quad9.net) by default. You can change it in each profile.

## Build

You need JDK 17 or newer and the Android SDK, with NDK 28.2.13676358 and CMake 3.22.1.

```sh
git clone https://github.com/Abdullah-Uppal/dsvpn-android.git
cd dsvpn-android
./gradlew assembleDebug
```

The APK is saved to `app/build/outputs/apk/debug/`.

To run the tests, connect a device or start an emulator. They replace the app's saved data, so don't use a phone you rely on. `TunnelEndToEndTest` needs a live server, so this leaves it out:

```sh
./gradlew connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.notClass=com.dsvpn.app.vpn.TunnelEndToEndTest
```

## Releasing

Pushing a version tag builds, signs and publishes a release:

```sh
git tag v1.2.3
git push origin v1.2.3
```

The [workflow](.github/workflows/release.yml) needs two repository secrets: `KEYSTORE_BASE64` (the signing keystore, base64-encoded) and `KEYSTORE_PASSWORD`. Add `KEY_PASSWORD` if the key has a different password.

## Credits

- [dsvpn](https://github.com/jedisct1/dsvpn) by Frank Denis: the protocol and the bundled Charm cipher, under the [MIT License](licenses/dsvpn.txt).
- [Hanken Grotesk](https://github.com/marcologous/hanken-grotesk): the app's font, under the [SIL Open Font License](licenses/hanken-grotesk.txt).

## License

[MIT](LICENSE). The dsvpn code and the font keep their own licenses, listed above.
