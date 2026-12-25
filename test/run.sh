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
print(base64.urlsafe_b64encode(json.dumps([{'t':'Miete zahlen','p':1,'r':($now+100)*1000},{'t':'Brot kaufen','r':($now+130)*1000}]).encode()).decode().rstrip('='))")
adb shell am start -W -a android.intent.action.VIEW -d "'https://todo-list43.netlify.app/teilen#d=$d'" $P >/dev/null; sleep 3
adb shell input tap 539 2040; sleep 4; shot 1-erlaubnis; tap 'Allow'; sleep 3; shot 2-akku; tap 'Allow'; sleep 2; shot 3-liste
echo "geplant $((now+100)) und $((now+130))"; adb shell dumpsys activity services $P | grep -E 'ServiceRecord|isForeground' | head -4
adb shell input keyevent HOME; adb shell am kill $P
while [ $(adb shell date +%s | tr -d '\r') -lt $((now+103)) ]; do sleep 1; done; shot 4-erste
while [ $(adb shell date +%s | tr -d '\r') -lt $((now+134)) ]; do sleep 1; done; shot 5-zweite
adb shell dumpsys notification --noredact | grep -E "android.title|when=|creationTime|mSound=|mVibration" | grep -vE null | head -20
adb shell dumpsys vibrator_manager | grep -i todopro | tail -6
adb shell dumpsys activity services $P | grep -c ServiceRecord
adb shell am start -W -n $P/.MainActivity >/dev/null; sleep 3; adb shell input tap 897 238; sleep 2; adb shell input swipe 500 2100 500 700 300; sleep 2; shot 6-pruefung
echo '--- WebView'; adb shell dumpsys webviewupdate | grep -i 'current webview'; echo '--- Fenster'; ui | grep -oE 'text="[^"]+"' | head -15
echo '--- Log'; adb logcat -d | grep -E "FATAL|Uncaught|SyntaxError|at com.todopro|Exception.*todopro" | tail -25
