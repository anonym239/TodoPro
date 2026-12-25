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
d=$(python3 -c "
import json,base64
print(base64.urlsafe_b64encode(json.dumps([{'t':'Miete zahlen','p':1,'c':1798000000000},{'t':'Brot kaufen'}]).encode()).decode().rstrip('='))")
adb shell am start -W -a android.intent.action.VIEW -c android.intent.category.BROWSABLE -d "'https://todo-list43.netlify.app/teilen#d=$d'" $P; sleep 3; shot 1-link
adb shell input tap 539 2040; sleep 2; shot 2-nach
adb shell input tap 897 238; sleep 2; shot 3-einst
adb shell input tap 539 1741; sleep 5; shot 4-json-teilen
adb shell input keyevent BACK; sleep 2
echo '{"app":"TodoPro","todos":[{"text":"Aus Datei","wichtig":true}]}' > /tmp/a.json; adb push /tmp/a.json /sdcard/Download/a.json
adb shell input tap 539 1978; sleep 6; shot 5-datei
tap 'a.json'; sleep 4; shot 6-aus-datei
adb shell input tap 539 2040; sleep 9; shot 7-liste
adb shell input tap 704 1091; sleep 9; shot 8-whatsapp; adb shell dumpsys activity activities | grep -m3 -iE 'topResumed|wa.me'
echo '--- Log'; adb logcat -d | grep -E "FATAL|Uncaught" | tail
