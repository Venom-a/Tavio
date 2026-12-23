Tavio 1.0.1 adds a new ad block for live streams to this open source Twitch client for Android.

**New**
- Ad block for live streams, on by default. When an ad starts, Tavio looks for a copy of the stream without ads and switches to it. Until it finds one, the ad is covered and muted, with a countdown to when the stream is back. It works in the player, the mini player and the background.
- Choose how ads are handled in Settings, under the player settings: **vaft** (the default), **stream proxy** or **off**

**Changed**
- If you used a stream proxy before, pick it again in the Ad block setting. Your chosen proxy is still saved.
- If the stream proxy doesn't answer, the stream now loads from Twitch instead of failing
- Going back to a live stream within a few minutes continues where Twitch left off, instead of opening the stream again

**Good to know**
- The ad block is new. Twitch doesn't always have a copy without ads, so you may see the cover for as long as the ad takes, usually about 30 seconds.
- The ad block works like the vaft script of [TwitchAdSolutions](https://github.com/pixeltris/TwitchAdSolutions).

**Install:** download the `.apk` below and open it on your phone (Android 5.0 or newer). It installs over earlier versions.
