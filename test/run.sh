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
adb install -r app/build/outputs/apk/release/app-release.apk
adb logcat -c
adb shell am start -W -n $P/.MainActivity; sleep 8; shot 1-start
now=$(adb shell date +%s | tr -d '\r')
d=$(python3 -c "
import json,base64
print(base64.urlsafe_b64encode(json.dumps([{'t':'Miete zahlen','p':True,'r':($now+75)*1000},{'t':'Brot kaufen','p':False,'r':($now+80)*1000}]).encode()).decode().rstrip('='))")
adb shell am start -W -a android.intent.action.VIEW -d "'todopro://import?d=$d'" $P; sleep 3; shot 2-frage
tap '(Übernehmen|ÜBERNEHMEN)'; sleep 2; shot 3-erlaubnis
tap '(Allow|Zulassen)'; shot 4-liste
echo '--- Rechte'; adb shell dumpsys package $P | grep -E 'POST_NOTIF|EXACT'
echo '--- Wecker'; adb shell dumpsys alarm | grep -A6 "$P" | head -40
adb shell input keyevent HOME; adb shell am kill $P
sleep 85; shot 5-danach
echo '--- Nachrichten'; adb shell dumpsys notification --noredact | grep -E "pkg=$P|android.title|android.text" | head -20
adb shell cmd statusbar expand-notifications; sleep 3; shot 6-offen
tap '(Erledigt)'; adb shell cmd statusbar collapse; adb shell am start -W -n $P/.MainActivity; sleep 4; shot 7-nach-erledigt
echo '--- Log'; adb logcat -d | grep -iE "AndroidRuntime|todopro|chromium.*(CONSOLE|Uncaught)" | tail -60
