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

<p align="center">
  <img width="19%" src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_stream_and_chat.jpg" alt="Live Twitch stream with chat, emotes and the reply menu">
  <img width="19%" src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_following.jpg" alt="Followed channels that are live">
  <img width="19%" src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_mini_player.jpg" alt="Mini player that keeps playing while you browse">
  <img width="19%" src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_search.jpg" alt="Search for Twitch streamers">
  <img width="19%" src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_channels.jpg" alt="List of followed streamers">
</p>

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
- Earlier messages when you open a live chat, from the free [recent-messages](https://recent-messages.robotty.de/) service
- Chat replay for past broadcasts

**Find streams**
- See which of the channels you follow are live
- Search streams, streamers and categories
- Channel pages with broadcasts, videos, clips and links

**Make it yours**
- Violet dark and light themes, plus the classic ones
- Adjustable card sizes and layouts

## Download

**With F-Droid**, which also installs new versions for you:

1. Open [this link](https://fdroid.link/#https://venom-a.github.io/Tavio/fdroid/repo?fingerprint=CE7E793AEC71B1825C7B2CA4DD74C363918AB756B331A600151A416A32150837) on your phone, or add this address in F-Droid under **Settings → Repositories**:
   ```
   https://venom-a.github.io/Tavio/fdroid/repo?fingerprint=CE7E793AEC71B1825C7B2CA4DD74C363918AB756B331A600151A416A32150837
   ```
2. Search for Tavio and install it.

This is Tavio's own repository, so F-Droid only finds the app after you add it.

**Without F-Droid:**

1. Open the [latest release](https://github.com/Venom-a/Tavio/releases/latest).
2. Download the file ending in `.apk`.
3. Open it on your phone and allow the install.

New versions install over older ones. You need Android 5.0 or newer and a Twitch account.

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
