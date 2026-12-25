"""Dans le téléphone virtuel : choisit de vrais fichiers, connecte un navigateur, tourne les pages. Journal et captures dans sortie/."""
import glob, os, re, subprocess, sys, time
from playwright.sync_api import sync_playwright
P = 'com.thousandlabs.sunnydeck'; os.makedirs('sortie', exist_ok=True); J = open('sortie/journal.txt', 'w'); rate = 0
def sh(c, **k): return subprocess.run('adb ' + c, shell=True, capture_output=True, timeout=120, **k).stdout
def dire(*a): print(*a, flush=True); print(*a, file=J, flush=True)
def v(b, m):
    global rate; dire('ok   ' if b else 'RATE ', m); rate |= not b
def ph(n): open(f'sortie/{n}.png', 'wb').write(sh('exec-out screencap -p'))
def noeuds():
    sh('shell uiautomator dump /sdcard/u.xml'); t = sh('shell cat /sdcard/u.xml').decode(errors='ignore'); r = []
    for n in re.findall(r'<node[^>]*>', t):
        g = lambda k: (re.search(' ' + k + r'="([^"]*)"', n) or [0, ''])[1]; b = list(map(int, re.findall(r'\d+', g('bounds')))); r.append(((g('text') or g('content-desc')).strip(), (b[0] + b[2]) // 2, (b[1] + b[3]) // 2))
    return r
def toucher(m, essais=6, long=False):
    for _ in range(essais):
        for t, x, y in noeuds():
            if re.fullmatch(m, t, re.I | re.S): sh(f'shell input swipe {x} {y} {x} {y} 900' if long else f'shell input tap {x} {y}'); time.sleep(1); return True
        time.sleep(1.5)
    dire('introuvable', m, [t for t, _, _ in noeuds() if t][:40]); return False
for _ in range(30):
    if b'Download' in sh('shell ls /sdcard'): break
    time.sleep(2)
for f in sorted(glob.glob('outils/test_ecran/docs/*')): sh(f'push {f} /sdcard/Download/'); sh(f'shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/{os.path.basename(f)}')
dire(sh('install app/build/outputs/apk/release/app-release.apk').decode()); sh('shell settings put global hide_error_dialogs 1'); time.sleep(20); dire(sh('shell ls -l /sdcard/Download').decode()); sh(f'shell pm grant {P} android.permission.POST_NOTIFICATIONS'); sh('logcat -c'); sh(f'shell am start -n {P}/com.thousandlabs.telecommande.MainActivity'); time.sleep(8); toucher('(wait|close app)', 1)
v(toucher('Écran'), 'onglet Écran'); ph('01-vide')
premier = True
for f in ('Cours.pdf', 'Expose.pptx', 'Rapport.docx', 'Photo.jpg', 'Planches.cbz', 'Film.webm'):
    toucher('Choisir des fichiers' if premier else 'Ajouter')
    time.sleep(2)
    if premier: ph('02-choix')
    if not toucher(re.escape(f), 3):  # hors des récents : dossier Download
        toucher('Show roots', 2); toucher('Downloads', 2); 
        if not toucher(re.escape(f), 2): sh('shell input swipe 500 1800 500 700 400'); v(toucher(re.escape(f), 3), 'fichier ' + f)
    time.sleep(3)
    if premier: ph('03-pdf')
    premier = False
    for _ in range(4): sh('shell input swipe 540 1900 540 500 200')
time.sleep(12); ph('04-liste'); dire([t for t, _, _ in noeuds() if t])
dire('notification', re.findall(r'android.title=\S+ \((.*?)\)', sh(f'shell dumpsys notification --noredact').decode(errors='ignore'))[:6]); dire(sh('shell dumpsys activity services ' + P).decode()[:900])
sh('forward tcp:8080 tcp:8080')
with sync_playwright() as pw:
    b = pw.chromium.launch(args=['--autoplay-policy=no-user-gesture-required']); x = b.new_context(viewport={'width': 1920, 'height': 1080}); p = x.new_page(); err = []; p.on('pageerror', lambda e: err.append(str(e)))
    r = p.goto('http://localhost:8080/'); time.sleep(2); num = p.inner_text('#num'); v(r.status == 200 and re.fullmatch(r'\d\d', num), 'demande affichée ' + num); p.screenshot(path='sortie/e1-attente.png'); ph('05-demande')
    v(x.request.get('http://localhost:8080/vue').status == 403 and x.request.get('http://localhost:8080/m/6').status == 403 and x.request.post('http://localhost:8080/ordre', data='a=suivant').status == 403, 'rien n’est visible avant l’accord'); v(num in [t for t, _, _ in noeuds()], 'même numéro sur le téléphone')
    v(toucher('Oui'), 'accord donné'); time.sleep(4); v(p.is_hidden('#attente') and p.locator('img.v').count() == 1, 'document affiché'); p.screenshot(path='sortie/e2-pdf.png'); ph('06-connecte')
    v(b.new_context().request.get('http://localhost:8080/vue').status == 403, 'autre visiteur refusé'); v(x.request.post('http://localhost:8080/ordre', data='a=suivant').status in (403, 404), 'ordre sans marque de la page ignoré')
    def bar(i): p.mouse.move(900, 500); p.mouse.move(905, 505); p.wait_for_timeout(300); p.click('#' + i); p.wait_for_timeout(1800)
    bar('suiv'); p.screenshot(path='sortie/e3-pdf-descendu.png'); bar('m2'); p.screenshot(path='sortie/e4-deux.png')
    def ouvrir(n): p.mouse.move(900, 500); p.mouse.move(905, 505); p.wait_for_timeout(300); p.click('#liste'); p.wait_for_timeout(300); c = p.locator('#cote button', has_text=n); ok = c.count() == 1; v(ok, 'prêt : ' + n); c.click() if ok else p.mouse.click(1500, 500); p.wait_for_timeout(3000); return ok
    if ouvrir('Expose'): v('/ 5' in p.inner_text('#cp'), '5 diapos : ' + p.inner_text('#cp')); p.screenshot(path='sortie/e5-pptx.png'); bar('suiv'); bar('suiv'); bar('suiv'); p.screenshot(path='sortie/e6-graphiques.png'); ph('07-pptx')
    if ouvrir('Rapport'): v('/ 2' in p.inner_text('#cp'), '2 pages : ' + p.inner_text('#cp')); p.screenshot(path='sortie/e7-docx.png')
    if ouvrir('Photo'): p.screenshot(path='sortie/e8-photo.png')
    if ouvrir('Planches'): v('/ 3' in p.inner_text('#cp'), '3 planches'); bar('m2'); p.screenshot(path='sortie/e9-planches.png')
    if ouvrir('Film'):
        p.wait_for_timeout(2500); t = p.evaluate("vid.currentTime"); v(t > 1, f'film lu, {t:.1f} s'); q = x.request.get('http://localhost:8080/m/6', headers={'Range': 'bytes=100-199'}); v(q.status == 206 and len(q.body()) == 100, 'lecture partielle'); p.screenshot(path='sortie/e10-film.png'); ph('08-film'); bar('jp'); v(p.evaluate('vid.paused'), 'pause')
    # télé DLNA simulée
    ip = re.search(rb'src (\S+)', sh('shell ip route get 10.0.2.2'))[1].decode(); BT = sorted(glob.glob(os.environ['ANDROID_HOME'] + '/build-tools/*'))[-1]; os.makedirs('/tmp/t', exist_ok=True)
    subprocess.run(f'javac -nowarn --release 8 -d /tmp/t outils/test_ecran/FausseTele.java 2>/dev/null; {BT}/d8 --output /tmp/t/tele.zip /tmp/t/*.class', shell=True); sh('push /tmp/t/tele.zip /data/local/tmp/tele.zip')
    tele = subprocess.Popen(['adb', 'shell', f'CLASSPATH=/data/local/tmp/tele.zip app_process / FausseTele {ip}'], stdout=open('sortie/tele.txt', 'w'), stderr=subprocess.STDOUT); time.sleep(4); ouvrir('Expose'); recu = lambda: open('sortie/tele.txt').read()
    for _ in range(4): sh('shell input swipe 540 700 540 1900 200')
    toucher('Écran ou ordinateur.*'); time.sleep(6); ph('11-choix-tele'); v(toucher(r'Samsung 7 Series \(49\)', 3), 'télé trouvée dans la liste'); time.sleep(4); ph('12-tele'); v('image/jpeg' in recu() and 'début ffd8' in recu() and 'ORDRE Play' in recu(), 'diapo reçue par la télé')
    n = recu().count('RECU'); bar('suiv'); time.sleep(2); v(recu().count('RECU') > n, 'diapo suivante envoyée'); ouvrir('Film'); time.sleep(5); v('video/webm' in recu() and '160372 octets' in recu(), 'film reçu en entier'); sh('shell input keyevent 24'); time.sleep(2); v('ORDRE SetVolume' in recu(), 'volume par les boutons du téléphone'); v(x.request.get('http://localhost:8080/d/mauvais/1/1.jpg').status == 403, 'jeton faux refusé'); dire(recu())
    # veille : l'affichage doit continuer
    ouvrir('Rapport'); sh('shell input keyevent 223'); time.sleep(25); bar('suiv'); p.wait_for_timeout(1500); v(p.is_hidden('#attente'), 'continue téléphone en veille'); sh('shell input keyevent 224'); sh('shell wm dismiss-keyguard'); time.sleep(2)
    ph('09-retour'); 
    for _ in range(4): sh('shell input swipe 540 1900 540 400 200')
    v(toucher('Arrêter l’affichage'), 'arrêt demandé'); toucher('Arrêter'); p.wait_for_timeout(9000); ph('10-arret'); v(p.is_visible('#attente'), 'écran prévenu de l’arrêt'); p.screenshot(path='sortie/e11-fin.png'); dire('ERREURS', err); rate |= bool(err)
l = sh('logcat -d').decode(errors='ignore'); g = [x for x in l.splitlines() if re.search(r'FATAL|AndroidRuntime|telecommande', x)]; dire('\n'.join(g[-40:])); v('FATAL EXCEPTION' not in l, 'aucun plantage'); v('Service' not in sh('shell dumpsys activity services ' + P).decode().replace('ACTIVITY MANAGER SERVICES', '') or 'EcranService' not in sh('shell dumpsys activity services ' + P).decode(), 'service arrêté')
sys.exit(rate)
