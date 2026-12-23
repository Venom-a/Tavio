Tavio 1.1.0 moves this open source Twitch client for Android to its own Twitch login and its own signing key.

**You need to install Tavio again this one time**
- Android sees this version as a new app, so it doesn't update version 1.0.1 or older. Install it, log in, then delete the old Tavio.
- Your settings don't move over. Your follows come from Twitch, so they are there after you log in.
- Later versions install over this one as usual.

**Why**
- Tavio now has its own app ID on Twitch, instead of using the one from Twire
- Releases are signed with a private key, so nobody else can make an update for your Tavio. The versions before were test builds.

**Changed**
- The login no longer asks for permission to change your follows, because Twitch doesn't let other apps do that

**Install:** download the `.apk` below and open it on your phone (Android 5.0 or newer).
