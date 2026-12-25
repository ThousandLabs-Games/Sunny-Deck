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
premier = True; faux = subprocess.Popen([sys.executable, 'outils/test_ecran/fausse_samsung.py']); import atexit; atexit.register(faux.kill)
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
    v('on' in p.get_attribute('#m0', 'class'), 'Lecture par défaut : ' + p.inner_text('#cp')); bar('suiv'); p.screenshot(path='sortie/e3-pdf-descendu.png'); bar('m3'); p.screenshot(path='sortie/e4-deux.png')
    def ouvrir(n): p.mouse.move(900, 500); p.mouse.move(905, 505); p.wait_for_timeout(300); p.click('#liste'); p.wait_for_timeout(300); c = p.locator('#cote button', has_text=n); ok = c.count() == 1; v(ok, 'prêt : ' + n); c.click() if ok else p.mouse.click(1500, 500); p.wait_for_timeout(3000); return ok
    if ouvrir('Expose'): v('/ 5' in p.inner_text('#cp'), '5 diapos : ' + p.inner_text('#cp')); p.screenshot(path='sortie/e5-pptx.png'); bar('suiv'); bar('suiv'); bar('suiv'); p.screenshot(path='sortie/e6-graphiques.png'); ph('07-pptx')
    if ouvrir('Rapport'): v(re.search('/ [3-6]', p.inner_text('#cp')), 'Word en lecture : ' + p.inner_text('#cp')); p.screenshot(path='sortie/e7-docx.png')
    if ouvrir('Photo'): p.screenshot(path='sortie/e8-photo.png')
    if ouvrir('Planches'): v('/ 3' in p.inner_text('#cp'), '3 planches'); bar('m3'); p.screenshot(path='sortie/e9-planches.png')
    if ouvrir('Film'):
        p.wait_for_timeout(2500); t = p.evaluate("vid.currentTime"); v(t > 1, f'film lu, {t:.1f} s'); q = x.request.get('http://localhost:8080/m/6', headers={'Range': 'bytes=100-199'}); v(q.status == 206 and len(q.body()) == 100, 'lecture partielle'); u = p.evaluate('vid.src'); import urllib.request; z = urllib.request.urlopen(urllib.request.Request(u, headers={'Range': 'bytes=0-9'})); v(z.status == 206, 'lecteur de la télé, sans cookie')
        v(b.new_context().request.get(u.split('?')[0] + '?j=faux').status == 403, 'jeton faux refusé'); [sh('shell input swipe 540 700 540 1900 200') for _ in range(4)]; from PIL import Image, ImageChops; import io
        def vue(): i = Image.open(io.BytesIO(sh('exec-out screencap -p'))).convert('L'); return i.crop((60, int(i.height * .22), i.width - 60, int(i.height * .42)))
        bar('jp') if p.evaluate('vid.paused') else 0; p.evaluate('vid.currentTime=1'); time.sleep(3); i1 = vue(); time.sleep(1.5); i2 = vue(); d = sum(1 for k in ImageChops.difference(i1, i2).resize((160, 70)).getdata() if k > 25); v(d > 60, f'vidéo animée sur le téléphone ({d})'); ph('20-apercu-video'); v(toucher('Masquer le grand écran'), 'masquer'); time.sleep(1.5); v(p.is_visible('#noir') and p.evaluate('vid.paused'), 'grand écran noir, vidéo en pause'); ph('21-masque'); t0 = p.evaluate('vid.currentTime'); toucher('Afficher à nouveau'); time.sleep(2.5); v(p.is_hidden('#noir') and p.evaluate('vid.currentTime') > t0 - .6, f"reprise là où elle s'était arrêtée : {t0:.1f} puis {p.evaluate('vid.currentTime'):.1f}"); p.screenshot(path='sortie/e10-film.png'); ph('08-film'); bar('m2'); v('plein' in p.get_attribute('#vid', 'class'), 'vidéo sans bandes'); bar('m1'); bar('jp'); v(p.evaluate('vid.paused'), 'pause')
    # pavé tactile
    haut = lambda: [sh('shell input swipe 540 700 540 1900 200') for _ in range(4)]; bas = lambda: [sh('shell input swipe 540 1900 540 700 300') for _ in range(4)]
    f = "(()=>{const c=document.querySelector('#toile'),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;let n=0;for(let i=3;i<d.length;i+=4)n+=d[i]>0;return n})()"
    ouvrir('Expose'); haut(); v('/ 5' in p.inner_text('#cp'), 'faire défiler le téléphone ne tourne pas les pages'); v(toucher('Pavé tactile'), 'pavé ouvert'); time.sleep(1); sh('shell input swipe 400 900 700 1100 500'); time.sleep(1); v(p.is_visible('#cu'), 'flèche : ' + p.evaluate("cu.style.left+' '+cu.style.top")); ph('13-pave'); p.screenshot(path='sortie/e12-fleche.png')
    toucher('Dessiner'); time.sleep(1); sh('shell input swipe 200 650 800 800 600'); time.sleep(2); v(p.evaluate(f) > 800, 'dessin du téléphone visible'); ph('14-dessin'); p.screenshot(path='sortie/e13-dessin.png'); toucher('Retour')
    # PDF prêt pour le tableau
    bas(); toucher('Options : Rapport.docx'); toucher('Enregistrer pour le tableau.*'); time.sleep(3); ph('15-enregistrer'); toucher('SAVE'); time.sleep(12); ph('16-enregistre'); q = sh('shell ls /sdcard/Download /sdcard/Documents').decode(); n = next((x for x in q.splitlines() if 'tableau' in x), ''); subprocess.run(['adb', 'pull', '/sdcard/Download/' + n.replace('\\', ''), 'sortie/tableau.pdf']); r = subprocess.run('pdfinfo sortie/tableau.pdf; pdftoppm -r 60 -png sortie/tableau.pdf sortie/t', shell=True, capture_output=True, text=True).stdout; v('960 x 540' in r, 'PDF pour le tableau : ' + ' '.join(re.findall(r'(?:Pages|Page size|File size):.*', r)))
    # télé Samsung par Wi-Fi
    toucher('Appareils'); toucher('Ajouter un appareil'); toucher('Télévision'); toucher('Télé Samsung par Wi-Fi.*'); time.sleep(7); ph('17-wifi'); [sh(f'shell input tap 300 {y}') for t, _, y in noeuds() if t == 'Ajouter']; sh('shell input text 10.0.2.2'); sh('shell input keyevent 111'); time.sleep(1); toucher('Ajouter'); time.sleep(6); ph('18-nom'); sh('shell input keyevent 66'); time.sleep(3); sam = lambda: open('sortie/samsung.txt').read() if os.path.exists('sortie/samsung.txt') else ''
    toucher('Volume plus'); time.sleep(2); toucher('OK'); time.sleep(4); ph('23-clavier'); v(any('attend votre texte' in t for t, _, _ in noeuds()), 'clavier ouvert tout seul'); v(b'mInputShown=true' in sh('shell dumpsys input_method'), 'clavier du téléphone visible'); sh('shell input text bon'); time.sleep(1); sh('shell input text jour'); time.sleep(2); ph('24-clavier-texte'); v('TEXTE bon\n' in sam() and 'TEXTE bonjour\n' in sam(), 'lettres reçues en direct'); sh('shell input keyevent 66'); time.sleep(2); v('FIN' in sam(), 'Entrée termine la saisie'); toucher('Grand écran'); time.sleep(3); ph('19-tele-wifi'); v('KEY_VOLUP' in sam(), 'touche reçue par la télé Wi-Fi'); v(re.search(r'URL http://10\.0\.2\.\d+:8080/', sam()), 'page ouverte sur la télé'); dire(sam()); toucher('Retour'); toucher('Écran')
    # télé DLNA simulée
    ip = re.search(rb'src (\S+)', sh('shell ip route get 10.0.2.2'))[1].decode(); BT = sorted(glob.glob(os.environ['ANDROID_HOME'] + '/build-tools/*'))[-1]; os.makedirs('/tmp/t', exist_ok=True)
    subprocess.run(f'javac -nowarn --release 8 -d /tmp/t outils/test_ecran/FausseTele.java 2>/dev/null; {BT}/d8 --output /tmp/t/tele.zip /tmp/t/*.class', shell=True); sh('push /tmp/t/tele.zip /data/local/tmp/tele.zip')
    tele = subprocess.Popen(['adb', 'shell', f'CLASSPATH=/data/local/tmp/tele.zip app_process / FausseTele {ip}'], stdout=open('sortie/tele.txt', 'w'), stderr=subprocess.STDOUT); time.sleep(4); ouvrir('Expose'); recu = lambda: open('sortie/tele.txt').read()
    for _ in range(4): sh('shell input swipe 540 700 540 1900 200')
    toucher('Écran ou ordinateur.*'); time.sleep(6); ph('11-choix-tele'); v(toucher(r'Samsung 7 Series \(49\)', 3), 'télé trouvée dans la liste'); time.sleep(4); ph('12-tele'); v('image/jpeg' in recu() and 'début ffd8' in recu() and 'ORDRE Play' in recu(), 'diapo reçue par la télé')
    n = recu().count('RECU'); bar('suiv'); time.sleep(2); v(recu().count('RECU') > n, 'diapo suivante envoyée'); ouvrir('Film'); time.sleep(5); v('video/webm' in recu() and f"{os.path.getsize('outils/test_ecran/docs/Film.webm')} octets" in recu(), 'film reçu en entier'); sh('shell input keyevent 24'); time.sleep(2); v('ORDRE SetVolume' in recu(), 'volume par les boutons du téléphone'); v(p.inner_text('#tt') != '' , 'page de la télé'); [sh('shell input swipe 540 700 540 1900 200') for _ in range(4)]; n = recu().count('image/jpeg'); toucher('Masquer le grand écran'); time.sleep(3); v(recu().count('image/jpeg') > n, 'télé masquée par une image noire'); ph('22-tele-masquee'); n = recu().count('video/webm'); toucher('Afficher à nouveau'); time.sleep(5); v(recu().count('video/webm') > n and 'ORDRE Seek' in recu(), 'film renvoyé et repris au bon moment'); v(x.request.get('http://localhost:8080/d/mauvais/1/1.jpg').status == 403, 'jeton faux refusé'); dire(recu())
    # envoi direct automatique : une télé dont le navigateur et le lecteur ont la même adresse
    ouvrir('Expose'); [sh('shell input swipe 540 700 540 1900 200') for _ in range(4)]; toucher(r'Samsung 7 Series \(49\).*'); time.sleep(5); [sh('shell input swipe 540 1900 540 700 200') for _ in range(3)]; ph('25-reglage'); [toucher('Déconnecter', 1) for _ in range(2)]; time.sleep(1); toucher('Fermer', 2); time.sleep(2)
    relais = subprocess.Popen(['adb', 'shell', f'toybox nc -L -p 8091 toybox nc {ip} 8080']); sh('forward tcp:8091 tcp:8091'); time.sleep(2); y = b.new_context(user_agent='Mozilla/5.0 (SMART-TV; LINUX; Tizen 5.0) AppleWebKit/537.36 Chrome/63 TV Safari/537.36'); s2 = y.new_page()
    try:
        s2.goto('http://localhost:8091/', timeout=20000); time.sleep(3); p.close(); v(toucher('Oui'), 'télé Samsung acceptée'); time.sleep(6); n = recu().count('video/webm'); [sh('shell input swipe 540 1700 540 900 300') for _ in range(2)]; toucher('Film.webm.*'); time.sleep(9); ph('26-auto'); v(recu().count('video/webm') > n, 'vidéo passée en envoi direct toute seule'); [sh('shell input swipe 540 700 540 1900 200') for _ in range(4)]; time.sleep(1); ph('27-auto-haut'); v(toucher('Revenir au navigateur de la télé', 2), 'bouton de retour'); s2.wait_for_timeout(4000); v(s2.evaluate('vid.currentTime') > 3 and not s2.evaluate('vid.paused'), f"reprise dans le navigateur à {s2.evaluate('vid.currentTime'):.1f} s"); s2.close(); s2 = None
    except Exception as e: v(False, 'relais : ' + repr(e)[:200])
    relais.kill(); p = x.new_page(); p.on('pageerror', lambda e: err.append(str(e))); p.goto('http://localhost:8080/'); time.sleep(3); toucher('Oui', 3); time.sleep(3); v(p.is_hidden('#attente'), 'écran accepté à nouveau')
    # veille : l'affichage doit continuer
    ouvrir('Rapport'); sh('shell input keyevent 223'); time.sleep(25); bar('suiv'); p.wait_for_timeout(1500); v(p.is_hidden('#attente'), 'continue téléphone en veille'); sh('shell input keyevent 224'); sh('shell wm dismiss-keyguard'); time.sleep(2)
    ph('09-retour'); 
    for _ in range(4): sh('shell input swipe 540 1900 540 400 200')
    v(toucher('Arrêter l’affichage'), 'arrêt demandé'); toucher('Arrêter'); p.wait_for_timeout(9000); ph('10-arret'); v(p.is_visible('#attente'), 'écran prévenu de l’arrêt'); p.screenshot(path='sortie/e11-fin.png'); dire('ERREURS', err); rate |= bool(err)
l = sh('logcat -d').decode(errors='ignore'); g = [x for x in l.splitlines() if re.search(r'FATAL|AndroidRuntime|telecommande', x)]; dire('\n'.join(g[-40:])); k = sh('logcat -b crash -d').decode(errors='ignore'); dire('PLANTAGES', [x[31:150] for x in k.splitlines() if 'Process:' in x or 'Fatal signal' in x]); 'Process: ' + P in k and dire(k[:5000]); v('Process: ' + P not in k and '>>> ' + P not in k, 'aucun plantage de Sunny Deck'); v('Service' not in sh('shell dumpsys activity services ' + P).decode().replace('ACTIVITY MANAGER SERVICES', '') or 'EcranService' not in sh('shell dumpsys activity services ' + P).decode(), 'service arrêté')
faux.terminate(); sys.exit(rate)
