"""Contrôle complet dans le téléphone virtuel : d'abord commandé par l'ordinateur, puis commandant un faux tableau. uiautomator coupe les services d'accessibilité : on ne s'en sert pas pendant la réception."""
import io, os, re, subprocess, sys, time
from PIL import Image
P = 'com.thousandlabs.sunnydeck'; os.makedirs('sortie', exist_ok=True); J = open('sortie/journal.txt', 'w'); rate = 0; JV = 'app/src/main/java/com/thousandlabs/telecommande/'
def sh(c): return subprocess.run('adb ' + c, shell=True, capture_output=True, timeout=120).stdout
def dire(*a): print(*a, flush=True); print(*a, file=J, flush=True)
def v(b, m):
    global rate; dire('ok   ' if b else 'RATE ', m); rate |= not b
def ph(n): d = sh('exec-out screencap -p'); open(f'sortie/{n}.png', 'wb').write(d); return Image.open(io.BytesIO(d)).convert('RGB')
def noeuds():
    sh('shell uiautomator dump /sdcard/u.xml'); t = sh('shell cat /sdcard/u.xml').decode(errors='ignore'); r = []
    for n in re.findall(r'<node[^>]*>', t): g = lambda k: (re.search(' ' + k + r'="([^"]*)"', n) or [0, ''])[1]; b = list(map(int, re.findall(r'\d+', g('bounds')))); r.append(((g('text') or g('content-desc')).strip(), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    return r
def toucher(m, essais=5):
    for _ in range(essais):
        for t, x, y in noeuds():
            if re.fullmatch(m, t, re.I | re.S): sh(f'shell input tap {x} {y}'); time.sleep(1.2); return True
        time.sleep(1.5)
    dire('introuvable', m, [t for t, _, _ in noeuds() if t][:30]); return False
def bouton(i):  # milieu du premier grand bouton bleu
    l = [y for y in range(200, i.height - 200, 6) if sum(abs(a - b) for a, b in zip(i.getpixel((200, y)), (0x3D, 0x43, 0xA8))) < 30]; return (i.width // 2, l[len(l) // 2]) if l else None
devant = lambda: (re.search(r'mCurrentFocus=.*', sh('shell dumpsys window').decode(errors='ignore')) or [''])[0]
os.makedirs('/tmp/b', exist_ok=True); subprocess.run(['javac', '-nowarn', '-encoding', 'UTF-8', '-d', '/tmp/b', JV + 'Lien.java', JV + 'Clavier.java', 'outils/test_ecran/Boite.java'], check=True)
def boite(*a): f = open('sortie/' + a[0] + '.txt', 'w'); return subprocess.Popen(['java', '-Dfile.encoding=UTF-8', '-cp', '/tmp/b', 'com.thousandlabs.telecommande.Boite', *a], stdin=subprocess.PIPE, stdout=f, stderr=subprocess.STDOUT)
lu = lambda n: open(f'sortie/{n}.txt', encoding='utf-8').read()
dire(sh('install app/build/outputs/apk/release/app-release.apk').decode()); sh('shell settings put global hide_error_dialogs 1'); [sh(f'shell pm grant {P} android.permission.{x}') for x in ('POST_NOTIFICATIONS', 'BLUETOOTH_CONNECT', 'BLUETOOTH_ADVERTISE')]; time.sleep(20); sh('logcat -c'); sh(f'shell am start -n {P}/com.thousandlabs.telecommande.MainActivity'); time.sleep(8); toucher('(wait|close app)', 1)
# ---- 1. l'appareil est commandé
v(toucher('Options') and toucher('Recevoir les commandes.*'), 'page de réception'); ph('c1-inactif'); sh(f'shell settings put secure enabled_accessibility_services {P}/com.thousandlabs.telecommande.Cible'); sh('shell settings put secure accessibility_enabled 1'); time.sleep(4); ph('c2-pret'); sh('forward tcp:18787 tcp:8787'); b = boite('appel', '18787'); time.sleep(4); n = (re.search(r'NUMERO (\d+)', lu('appel')) or [0, ''])[1]; i = ph('c3-numero'); v(n, 'demande avec le numéro ' + n); q = bouton(i); q and sh(f'shell input tap {q[0]} {q[1]}'); time.sleep(3); v('LIE' in lu('appel'), 'accord donné sur l’écran'); ph('c4-lie')
def ordre(t, a=1.5): b.stdin.write((t + '\n').encode()); b.stdin.flush(); time.sleep(a)
ordre('m 60 40'); a = ph('c5-fleche'); f0 = devant(); ordre('touche accueil', 3); v(P in f0 and P not in devant(), 'bouton Accueil : ' + devant()[-70:]); ordre('m -30 0'); c = ph('c6-accueil')
ordre('touche applis', 3); ph('c7-applis'); ordre('touche accueil', 2)
sh('shell am start -a android.settings.SETTINGS'); time.sleep(5); x1 = ph('c8-reglages'); ordre('roue -4', 2.5); x2 = ph('c9-defile'); from PIL import ImageChops; dif = lambda p, q: sum(ImageChops.difference(p, q).convert('L').point(lambda z: 255 if z > 40 else 0).resize((108, 240)).getdata()) // 255; v(dif(x1, x2) > 800, f'défilement ({dif(x1, x2)})'); ordre('clic', 4); v(dif(x2, ph('c10-clic')) > 800, 'clic sous la flèche'); ordre('touche retour', 2)
sh("shell am start -a android.intent.action.INSERT -t vnd.android.cursor.dir/contact"); time.sleep(6); ph('c11-champ'); dire(devant()); sh('shell am start -a android.settings.APP_SEARCH_SETTINGS'); time.sleep(5); ordre('texte Été au bureau', 2); ordre('touche effacer', 1.5); ph('c12-texte')
vol = lambda: re.search(r'STREAM_MUSIC:.*?streamVolume:(\d+)', sh('shell dumpsys audio').decode(errors='ignore'), re.S)[1]; v0 = vol(); ordre('touche vol+', 1); ordre('touche vol+', 1); v(int(vol()) > int(v0), f'volume {v0} vers {vol()}'); ordre('encore', 3); v('RELIE' in lu('appel'), 'retour sans numéro'); ordre('ouvrir http://10.0.2.2:9/', 4); v(P not in devant() and 'settings' not in devant().lower(), 'page ouverte : ' + devant()[-80:]); ordre('ouvrir https://exemple.test/', 2); ph('c13-page')
sh('shell input keyevent 4'); sh('shell am start -a android.settings.APP_SEARCH_SETTINGS'); time.sleep(5); ordre('texte Été au bureau', 2); ordre('touche effacer', 2); ph('c14-texte'); t = [z for z, _, _ in noeuds()]; v(any('Été au burea' in z and 'bureau' not in z for z in t), f'texte écrit et effacé : {t[:8]}'); b.kill(); sh('shell settings put secure enabled_accessibility_services null'); time.sleep(2)
# ---- 2. le téléphone commande
e = boite('ecoute', '8787'); sh(f'shell am force-stop {P}'); sh(f'shell am start -n {P}/com.thousandlabs.telecommande.MainActivity'); time.sleep(6); toucher('Écran'); v(toucher('Contrôler tout l’écran'), 'page de contrôle'); time.sleep(4); ph('d1-choix'); dire('BLUETOOTH', [z for z, _, _ in noeuds() if re.search('luetooth|visible|fabricant|Préparation', z)])
for _ in range(2): sh('shell input swipe 540 1900 540 900 300')
toucher('Taper l’adresse.*'); time.sleep(1); sh('shell input text 10.0.2.2'); sh('shell input keyevent 66'); time.sleep(3); ph('d2-numero'); time.sleep(4); ph('d3-souris'); v('LIE' in lu('ecoute'), 'tableau associé'); sh('shell input swipe 400 900 700 1000 400'); sh('shell input tap 500 900'); time.sleep(1); toucher('Présenter'); toucher('Suivant'); ph('d4-presenter'); toucher('Clavier'); toucher('Envoyer', 1); y = next((y for t, _, y in noeuds() if t == 'Envoyer'), 0); sh(f'shell input tap 300 {y}'); time.sleep(1); sh('shell input text bonjour'); sh('shell input keyevent 66'); time.sleep(1); sh('shell input keyevent 4'); sh('shell input keyevent 24'); time.sleep(1.5); l = lu('ecoute'); v(re.search('ORDRE m [1-9]', l) and 'ORDRE clic' in l, 'souris et clic envoyés'); v('ORDRE touche suivant' in l and 'ORDRE texte bonjour' in l, 'présentation et texte envoyés'); v('ORDRE touche vol+' in l, 'volume par les boutons du téléphone')
e.kill(); time.sleep(3); ph('d5-coupure'); v(any('coupée' in z for z, _, _ in noeuds()), 'coupure signalée'); dire(l[:1200])
l = sh('logcat -d').decode(errors='ignore'); dire('\n'.join([x[:220] for x in l.splitlines() if re.search(r'FATAL|telecommande\.|BluetoothHidDevice', x)][-25:])); k = sh('logcat -b crash -d').decode(errors='ignore'); dire('PLANTAGES', [x[31:150] for x in k.splitlines() if 'Process:' in x or 'Fatal signal' in x]); 'Process: ' + P in k and dire(k[:5000]); v('Process: ' + P not in k and '>>> ' + P not in k, 'aucun plantage de Sunny Deck'); sys.exit(rate)
