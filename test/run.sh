mkdir -p out; exec > out/log.txt 2>&1
P=com.todopro.basic
shot(){ adb exec-out screencap -p > out/$1.png; }
ui(){ adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb shell cat /sdcard/u.xml; }
tap(){ x=$(ui | python3 -c "
import sys,re
t=sys.stdin.read()
for m in re.finditer(r'<node [^>]*>',t):
    n=m.group(0)
    a=re.search(r' text=\"([^\"]*)\"',n);d=re.search(r'content-desc=\"([^\"]*)\"',n)
    if re.fullmatch(r'''$1''',(a and a.group(1)) or (d and d.group(1)) or '',re.I):
        b=list(map(int,re.findall(r'\d+',re.search(r'bounds=\"([^\"]*)\"',n).group(1))));print((b[0]+b[2])//2,(b[1]+b[3])//2);break"); echo "tap $1 -> $x"; [ -n "$x" ] && adb shell input tap $x; sleep 2; }
adb install -r app/build/outputs/apk/release/app-release.apk; adb logcat -c
adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 8
now=$(adb shell date +%s | tr -d '\r')
d=$(python3 -c "
import json,base64
print(base64.urlsafe_b64encode(json.dumps([{'t':'Miete zahlen','p':True},{'t':'Brot kaufen','p':False}]).encode()).decode().rstrip('='))")
adb shell am start -W -a android.intent.action.VIEW -d "'todopro://import?d=$d'" $P >/dev/null; sleep 3
tap '(Übernehmen|ÜBERNEHMEN)'; shot 1-liste
adb shell input tap 756 946; sleep 2; shot 1b-glocke; adb shell input tap 290 1319; sleep 2; sleep 1; tap "Don.*t allow"; shot 2-abgelehnt
adb shell input tap 540 999; sleep 2; shot 3-frage; tap 'Allow'; sleep 1; shot 4-erlaubt
echo '--- Wecker'; adb shell dumpsys alarm | grep -iE "alarmclock|$P" | head -12
adb shell input tap 900 238; sleep 2; shot 5-einst
adb shell input tap 540 1796; sleep 1; adb shell input keyevent HOME; adb shell am kill $P; sleep 14; shot 6-test
echo '--- Nachrichten'; adb shell dumpsys notification --noredact | grep -E "pkg=$P|android.title|android.text" | head
adb shell cmd statusbar expand-notifications; sleep 3; shot 7-offen
echo '--- Log'; adb logcat -d | grep -E "FATAL|Uncaught" | tail
