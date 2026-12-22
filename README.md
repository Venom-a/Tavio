<p align="center">
  <img width="112" src="fastlane/metadata/android/en-US/images/icon.png" alt="Tavio logo">
</p>

<h1 align="center">Tavio</h1>

<p align="center">An open source, ad-free Twitch browser and stream player for Android.</p>

## Features

- Built-in adblock
- VODs with chat replay
- Custom emotes (BTTV, FFZ and 7TV)
- Picture-in-picture mode
- Violet dark and light themes, plus the classic ones
- Adjustable card sizes and layouts
- Twitch account support

## Download

Tavio is in early testing, so there are only test builds for now:

1. Open the [Releases page](https://github.com/Venom-a/Tavio/releases).
2. Under the newest build, download the file ending in `.apk`.
3. Open it on your phone and allow the install.

New test builds install over older ones.

## Donate

Tavio is free and open source. If you like it, you can support its development on Ko-fi:

[![Donate on Ko-fi](https://ko-fi.com/img/githubbutton_sm.svg)](https://ko-fi.com/venom21)

## Build it yourself

You need JDK 17 and the Android SDK, or a recent version of [Android Studio](https://developer.android.com/studio).

```
git clone https://github.com/Venom-a/Tavio
cd Tavio
./gradlew assembleDebug
```

The APK is saved in `app/build/outputs/apk/debug`.

## Credits

Tavio is a modified version of [Twire](https://github.com/twireapp/Twire), with a new name, logo and design. Twire is itself a fork of [Pocket Plays for Twitch](https://github.com/SebastianRask/Pocket-Plays-for-Twitch).

Tavio is not affiliated with Twitch or with the Twire developers. Please don't report problems with Tavio to them.

## License

Tavio is licensed under the [GNU General Public License v3](LICENSE), like the projects it is based on.

Copyright notice for: [the Twire contributors](https://github.com/twireapp/Twire/graphs/contributors), [SebastianRask](https://github.com/SebastianRask), [alexzorin](https://github.com/alexzorin)
