#!/bin/bash
P=app.tavio.player.debug; A=$P/com.perflyst.twire.activities.StartUpActivity; rm -rf shots; mkdir -p shots
# fixes under test 3
shot(){ adb exec-out screencap -p > "shots/$1.png"; }
tap(){ adb shell uiautomator dump /sdcard/u.xml 2>&1 | tail -1 >> shots/dump.txt; adb shell cat /sdcard/u.xml > shots/ui.xml
 xy=$(python3 - "$1" <<'PY'
import re,sys
s=open('shots/ui.xml').read()
m=re.search(r'<node[^>]*(?:text|resource-id)="'+sys.argv[1]+r'"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',s,re.I)
print(*( [(int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2] if m else []))
PY
); echo "tap $1 -> $xy" >> shots/log.txt; [ -n "$xy" ] && [ -z "$3" ] && adb shell input tap $xy; sleep "${2:-4}"; }
back(){ adb shell input keyevent 4; sleep "${1:-3}"; }

I="$P:id"
longtap(){ tap "$1" 0 dry; [ -n "$xy" ] && set -- $xy && adb shell input swipe $1 $2 $1 $2 1500; sleep "${4:-4}"; }
say(){ echo "$V: $1 | alive=$(adb shell pidof $P) | $(adb shell dumpsys activity top | grep -oE '(Welcome|Login|ConfirmSetup|MyStreams|TopStreams|TopGames|MyChannels|Search)Fragment\{[^}]*\}' | cut -d'{' -f1 | sort | uniq -c | tr '\n' ' ')" >> shots/log.txt; }
fresh(){ adb shell pm clear $P >/dev/null; adb logcat -b crash -c; adb shell am start -W -n $A >/dev/null; sleep 9; }
crash(){ adb logcat -d -b crash > shots/${V}_$1_crash.txt; echo "$V $1 crashes: $(grep -c "Process: $P" shots/${V}_$1_crash.txt)" >> shots/log.txt; }
news(){ tap "$I/done_button" 3; }

setup(){ fresh; tap "$I/continue_circle" 6; longtap "$I/skip_text"; sleep 9; news; tap "$I/tab_live" 5; }
r(){ python3 -c "import random;print(round(random.uniform($1,$2),2))"; }
t(){ adb shell input tap $1 $2; }
adb shell settings put global hide_error_dialogs 1; adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
unblock(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; if adb shell cat /sdcard/u.xml | grep -q "responding"; then echo "system pop-up closed" >> shots/log.txt; tap "Wait" 2; tap "Close app" 2; fi; }
sleep 45; unblock
V=after; adb install -r /tmp/apk/after.apk
setup; unblock; say "after setup"
# Donate from the profile menu, and from Settings
tap "$I/nav_profile" 4; shot after_K1_menu; tap "$I/donate_container" 9; shot after_K2_donate
echo "after Donate in the menu: $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity')" >> shots/log.txt
adb logcat -d | grep -iE "START u0.*(ko-fi|VIEW)" | tail -3 | cut -c1-220 >> shots/log.txt
adb shell am force-stop com.android.chrome; sleep 2; adb shell am start -W -n $A >/dev/null; sleep 3
tap "$I/nav_profile" 4; tap "$I/settings_container" 5; shot after_K3_settings; tap "Donate" 9; shot after_K4_donate_from_settings
echo "after Donate in Settings: $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity')" >> shots/log.txt
adb shell am force-stop com.android.chrome; sleep 2; adb shell am start -W -n $A >/dev/null; sleep 3; back 3; say "back from settings"; crash K
# Leave a stream while its chat is still connecting and return: every message once, with the subscription
tap "$I/tab_live" 5; t 540 600; sleep 2.5; t 540 850; sleep 3; adb shell input keyevent 4; sleep 30; shot after_H2_chat_after_return; crash H2
exit 0
