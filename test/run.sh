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
print(base64.urlsafe_b64encode(json.dumps([{'t':'Milch','r':($now+110)*1000},{'t':'Miete','p':1,'r':($now+150)*1000}]).encode()).decode().rstrip('='))")
adb shell am start -W -a android.intent.action.VIEW -d "'https://todo-list43.netlify.app/teilen#d=$d'" $P >/dev/null; sleep 3
adb shell input tap 539 2040; sleep 4; tap 'Allow'; sleep 3; tap 'Allow'; sleep 2
adb shell input tap 897 238; sleep 2; adb shell input swipe 500 2100 500 500 300; sleep 2
y=$(ui | python3 -c "
import sys,re
m=re.search(r'text=\"Nachricht testen[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]',sys.stdin.read())
print((int(m.group(1))+int(m.group(3)))//2,(int(m.group(2))+int(m.group(4)))//2) if m else None"); echo "Test-Knopf $y"
adb shell input tap $y; echo "Test getippt bei $(( $(adb shell date +%s | tr -d '\r') - now ))"
adb shell input keyevent HOME; adb shell am kill $P
N(){ echo "+$(( $(adb shell date +%s | tr -d '\r') - now ))s: $(adb shell dumpsys notification --noredact | grep -A400 'Notification List' | grep -B0 'android.title=String' | sort -u | grep -vE 'Serial|keyboard|USB' | tr -s ' ' | tr '\n' ';')"; }
while [ $(( $(adb shell date +%s | tr -d '\r') - now )) -lt 170 ]; do N; sleep 7; done
echo '--- Vibrationen'; (adb shell dumpsys vibrator_manager || adb shell dumpsys vibrator) | grep -iE 'todopro' | cut -c1-330 | tail -12
echo '--- WebView'; adb shell dumpsys webviewupdate | grep -i 'current webview'; echo '--- Fenster'; ui | grep -oE 'text="[^"]+"' | head -15
echo '--- Log'; adb logcat -d | grep -E "FATAL|Uncaught|SyntaxError|at com.todopro|Exception.*todopro" | tail -25
