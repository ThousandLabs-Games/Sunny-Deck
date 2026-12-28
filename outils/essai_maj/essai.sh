#!/bin/bash
# Installe d'anciennes versions, ouvre l'onglet Applis et met tout à jour. Journal et captures dans sortie/.
set -x; mkdir -p sortie; J=sortie/journal.txt; : > $J
v() { adb shell dumpsys package $1 | grep -m1 versionName | tr -d ' \r'; }
ph() { adb exec-out screencap -p > sortie/$1.png; }
# Tone Dial : avant-dernière version, pour essayer le petit correctif (catalogue attendu jusqu'à 10 min)
for i in $(seq 1 40); do curl -sfL -o cat.json https://github.com/ThousandLabs-Games/Sunny-Deck/releases/download/correctifs/correctifs.json && break; sleep 15; done
U=$(curl -sL "https://api.github.com/repos/ThousandLabs/Tone-Dial/releases?per_page=2" | python3 -c "import json,sys;r=json.load(sys.stdin);print(next(a['browser_download_url'] for a in r[1]['assets'] if a['name'].endswith('.apk')))")
TD=$(echo "$U" | grep -oE '/v[^/]+/' | tr -d '/v'); echo "Tone Dial de départ $TD, catalogue $(wc -c < cat.json 2>/dev/null) octets" >> $J
curl -sL -o td.apk "$U"
curl -sL -o ta.apk https://github.com/ThousandLabs/Thousand-Admin/releases/download/v3.10/Thousand-Admin.apk
ls -l *.apk >> $J
adb install td.apk >> $J 2>&1; adb install ta.apk >> $J 2>&1; adb install app/build/outputs/apk/release/app-release.apk >> $J 2>&1
echo "AVANT tonedial $(v com.thousandlabs.tonedial) admin $(v com.thousandlabs.admin)" >> $J
adb shell appops set com.thousandlabs.sunnydeck REQUEST_INSTALL_PACKAGES allow
adb shell settings put global hide_error_dialogs 1; adb shell input keyevent 3; sleep 25
adb logcat -c; adb shell am start -n com.thousandlabs.sunnydeck/com.thousandlabs.telecommande.MainActivity; sleep 8
T=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); L=${T%x*}; H=${T#*x}
toucher() { # touche le premier élément dont le texte correspond
  adb shell uiautomator dump /sdcard/u.xml >/dev/null 2>&1; adb pull -q /sdcard/u.xml u.xml >/dev/null 2>&1
  B=$(python3 - "$1" <<'P'
import re,sys
t=open('u.xml',encoding='utf-8',errors='ignore').read()
for n in re.findall(r'<node[^>]*>',t):
    x=(re.search(r' text="([^"]*)"',n) or [0,''])[1]+(re.search(r'content-desc="([^"]*)"',n) or [0,''])[1]
    if re.fullmatch(sys.argv[1],x.strip()):
        a=list(map(int,re.findall(r'\d+',re.search(r'bounds="([^"]*)"',n)[1]))); print((a[0]+a[2])//2,(a[1]+a[3])//2); break
P
); [ -n "$B" ] && adb shell input tap $B && return 0; return 1; }
toucher '(?i)wait|close app'; toucher 'Applis' || adb shell input tap $((L*7/10)) $((H-150)); sleep 12; ph 1-liste
toucher 'Tout mettre à jour' && echo "bouton trouvé" >> $J
sleep 4
if adb shell dumpsys activity activities | grep -m1 -i topResumed | grep -qi settings; then # Android demande l'autorisation : on l'accorde comme l'utilisateur, puis on recommence
  echo "autorisation demandée" >> $J; toucher '(?i)allow from this source' || adb shell input tap $((L*93/100)) $((H*43/100)); sleep 2; ph 2-autorisation
  adb shell input keyevent 4; sleep 4; toucher 'Tout mettre à jour' && echo "bouton trouvé (2)" >> $J; sleep 2; ph 2-debut; fi
for i in $(seq 1 30); do sleep 5; ph 2-pendant; toucher '(?i)(update|install|mettre à jour|installer)' && { echo "confirmation $i" >> $J; sleep 2; }
  A=$(v com.thousandlabs.tonedial); B=$(v com.thousandlabs.admin); [ "$A" != "versionName=$TD" ] && [ "$B" != "versionName=3.10" ] && break; done
sleep 6; ph 3-fin; echo "APRES tonedial $(v com.thousandlabs.tonedial) admin $(v com.thousandlabs.admin)" >> $J
adb logcat -d | grep -E "AndroidRuntime|SunnyDeck|PackageInstaller|correctif" | tail -60 >> $J
cat $J
