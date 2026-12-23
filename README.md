<p align="center">
  <img width="112" src="fastlane/metadata/android/en-US/images/icon.png" alt="Tavio, open source Twitch client for Android">
</p>

<h1 align="center">Tavio: open source Twitch client for Android</h1>

<p align="center">A free, lightweight alternative Twitch app for Android, with 7TV, BTTV and FFZ emotes, chat replay, a mini player and ad blocking.</p>

<p align="center">
  <a href="https://github.com/Venom-a/Tavio/releases/latest"><img src="https://img.shields.io/github/v/release/Venom-a/Tavio?label=download&color=8b5cf6" alt="Download the latest Tavio APK"></a>
  <img src="https://img.shields.io/badge/Android-5.0%2B-8b5cf6" alt="Android 5.0 or newer">
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPLv3-8b5cf6" alt="GPLv3 license"></a>
</p>

Tavio is a Twitch stream player and browser for Android phones and tablets. Watch live streams, past broadcasts (VODs) and clips, and chat with your Twitch account.

## Features

**Watch**
- Live streams, past broadcasts, highlights and clips
- Mini player inside the app, and picture-in-picture outside it
- Audio-only mode, background playback and a sleep timer
- Playback speed and silence skipping
- Ad block for live streams: looks for a copy without ads, and hides the ad if there is none. You can also use a stream proxy, or turn it off.

**Chat**
- 7TV, BetterTTV (BTTV) and FrankerFaceZ (FFZ) emotes
- Replies, mentions, badges, subscriptions and raids
- Chat replay for past broadcasts

**Find streams**
- See which of the channels you follow are live
- Search streams, streamers and categories
- Channel pages with broadcasts, videos, clips and links

**Make it yours**
- Violet dark and light themes, plus the classic ones
- Adjustable card sizes and layouts

## Download

1. Open the [latest release](https://github.com/Venom-a/Tavio/releases/latest).
2. Download the file ending in `.apk`.
3. Open it on your phone and allow the install.

New versions install over older ones. Only 1.0.1 and older have to be replaced: install the new version, log in and delete the old one. You need Android 5.0 or newer and a Twitch account.

## Questions

**Is Tavio free?** Yes. It is free and open source, and has no ads of its own.

**Does it block Twitch ads?** In live streams, Tavio looks for a copy of the stream without ads (the "vaft" method). If Twitch has none at that moment, it hides and mutes the ad and shows how long it takes, so you may still have to wait. You can change this in the player settings.

**Does it support 7TV, BTTV and FFZ emotes?** Yes, all three, in live chat and in chat replay.

**Can I follow channels in Tavio?** Twitch doesn't allow other apps to follow or unfollow. Do it on Twitch and Tavio picks up the change.

**Why isn't it on Google Play?** For now, new versions are only published here on GitHub.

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

The ad block works like the vaft script of [TwitchAdSolutions](https://github.com/pixeltris/TwitchAdSolutions).

Tavio is not affiliated with Twitch or with the Twire developers. Please don't report problems with Tavio to them.

## License

Tavio is licensed under the [GNU General Public License v3](LICENSE), like the projects it is based on.

Copyright notice for: [the Twire contributors](https://github.com/twireapp/Twire/graphs/contributors), [SebastianRask](https://github.com/SebastianRask), [alexzorin](https://github.com/alexzorin)
