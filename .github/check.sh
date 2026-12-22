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
for V in before after; do
  adb uninstall $P >/dev/null 2>&1; adb install -r /tmp/apk/$V.apk
  setup; unblock; say "after setup"; adb shell input tap 540 600; sleep 6; tap "$I/stream_info_title" 5; shot ${V}_H1_channel; back 4; back 4
  # Open a stream, tap the bar under the video and go back again, at random speeds
  n=0; adb logcat -b crash -c
  for i in $(seq 18); do
    if [ -z "$(adb shell pidof $P)" ] || [ $((i % 9)) = 1 ]; then adb shell am force-stop $P; adb shell am start -W -n $A >/dev/null; sleep 5; back 1; adb shell am start -W -n $A >/dev/null; sleep 3; tap "$I/tab_live" 3; fi
    a=$(r 0.6 3); b=$(r 0.05 0.9); c=$(r 0.1 1.2)
    t 540 600; sleep $a; t 540 850; sleep $b; adb shell input keyevent 4; sleep $c; adb shell input keyevent 4; sleep 2
    if [ -z "$(adb shell pidof $P)" ]; then n=$((n+1)); echo "$V round $i: app gone after waits $a $b $c" >> shots/log.txt; fi
  done
  sleep 4; crash H
  # The chat closes while it is still connecting, then opens again: nothing may show twice
  adb shell am force-stop $P; adb shell am start -W -n $A >/dev/null; sleep 6; tap "$I/tab_live" 4
  t 540 600; sleep 2; t 540 850; sleep 2; adb shell input keyevent 4; sleep 28; shot ${V}_H2_chat_after_return; crash H2
done
adb logcat -b crash -c; adb shell am force-stop $P; adb shell am start -W -n $A >/dev/null; sleep 6
tap "$I/nav_profile" 3; shot after_K1_menu; tap "$I/donate_container" 6; shot after_K2_donate; echo "donate opened: $(adb shell dumpsys activity activities | grep -m1 -E 'topResumedActivity|mResumedActivity')" >> shots/log.txt
adb shell am force-stop com.android.chrome; adb shell am start -W -n $A >/dev/null; sleep 3; tap "$I/nav_profile" 3; tap "$I/settings_container" 4; shot after_K3_settings; crash K
for seed in 201; do
  adb logcat -b crash -c; adb shell am force-stop $P; adb shell am start -W -n $A > /dev/null; sleep 5; tap "$I/tab_live" 3
  adb shell monkey -p $P -s $seed --throttle 90 --pct-touch 62 --pct-motion 12 --pct-majornav 4 --pct-nav 0 --pct-trackball 0 --pct-syskeys 12 --pct-appswitch 3 --pct-rotation 3 --pct-anyevent 4 --ignore-crashes --ignore-timeouts --ignore-security-exceptions 2000 > shots/monkey_$seed.txt 2>&1
  adb logcat -d -b crash > shots/crash_$seed.txt; echo "monkey $seed: $(tail -2 shots/monkey_$seed.txt | head -1) crashes $(grep -c "Process: $P" shots/crash_$seed.txt)" >> shots/log.txt; tail -5 shots/monkey_$seed.txt > t && mv t shots/monkey_$seed.txt
  adb shell settings put system user_rotation 0
done
exit 0
