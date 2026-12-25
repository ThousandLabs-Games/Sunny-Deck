#!/usr/bin/env python3
"""1) Serveur et télés DLNA avec une fausse télé. 2) Page du grand écran dans Chromium, avec un faux téléphone. Images dans /tmp/v."""
import sys; sys.path.insert(0, __file__.rsplit('/', 1)[0])
import http.server, json, os, re, socket, struct, subprocess, sys, threading, time, urllib.parse, io
R = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__)))); os.makedirs('/tmp/v', exist_ok=True)
s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
try: s.connect(('8.8.8.8', 53)); IP = s.getsockname()[0]
except OSError: IP = '127.0.0.1'
s.close()
TV = dict(vol=10, pos=0, etat='STOPPED', refus=1, recu=[])
class Tele(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def rep(s, c, t): b = t.encode(); s.send_response(c); s.send_header('Content-Length', str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_GET(s):
        sv = ''.join(f'<service><serviceType>urn:schemas-upnp-org:service:{n}:1</serviceType><controlURL>/ctl/{n}</controlURL></service>' for n in ('RenderingControl', 'AVTransport'))
        s.rep(200, f'<?xml version="1.0"?><root xmlns="urn:schemas-upnp-org:device-1-0"><device><friendlyName>Télé du salon &amp; co</friendlyName><UDN>uuid:1</UDN><serviceList>{sv}</serviceList></device></root>')
    def do_POST(s):
        c = s.rfile.read(int(s.headers['Content-Length'])).decode(); a = s.headers['SOAPACTION'].strip('"').split('#')[1]; g = lambda n: (re.search(f'<{n}>(.*?)</{n}>', c, re.S) or [0, ''])[1]; o = ''
        import xml.dom.minidom as x; x.parseString(c)
        if a == 'SetAVTransportURI':
            if TV['refus']: TV['refus'] = 0; return s.rep(500, '<s:Fault><errorCode>701</errorCode></s:Fault>')
            m = x.parseString(x.parseString(c).getElementsByTagName('CurrentURIMetaData')[0].firstChild.data); assert m.getElementsByTagName('dc:title')[0].firstChild.data == 'Cours <1> & suite.pdf'
        elif a == 'Play': TV['etat'] = 'PLAYING'
        elif a == 'Pause': TV['etat'] = 'PAUSED_PLAYBACK'
        elif a == 'Stop': TV['etat'] = 'STOPPED'
        elif a == 'SetVolume': TV['vol'] = int(g('DesiredVolume'))
        elif a == 'GetVolume': o = f"<CurrentVolume>{TV['vol']}</CurrentVolume>"
        elif a == 'Seek': h = g('Target').split(':'); TV['pos'] = int(h[0]) * 3600 + int(h[1]) * 60 + int(h[2])
        elif a == 'GetPositionInfo': o = f"<TrackDuration>0:10:00</TrackDuration><RelTime>0:{TV['pos']//60:02}:{TV['pos']%60:02}</RelTime>"
        elif a == 'GetTransportInfo': o = f"<CurrentTransportState>{TV['etat']}</CurrentTransportState>"
        else: return s.rep(500, '<s:Fault><errorCode>401</errorCode></s:Fault>')
        s.rep(200, f'<s:Envelope><s:Body><u:{a}Response>{o}</u:{a}Response></s:Body></s:Envelope>')
tv = http.server.ThreadingHTTPServer((IP, 0), Tele); threading.Thread(target=tv.serve_forever, daemon=True).start()
def ssdp():
    u = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); u.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); u.bind(('', 1900)); u.setsockopt(socket.IPPROTO_IP, socket.IP_ADD_MEMBERSHIP, socket.inet_aton('239.255.255.250') + socket.inet_aton(IP))
    r = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); r.bind((IP, 0))
    while True:
        d, q = u.recvfrom(2048)
        if b'M-SEARCH' in d:
            r.sendto(b'HTTP/1.1 200 OK\r\nLOCATION: http://10.9.9.9:80/piege\r\n\r\n', q)
            r.sendto(f'HTTP/1.1 200 OK\r\nLocation: http://{IP}:{tv.server_port}/dmr\r\n\r\n'.encode(), q)
threading.Thread(target=ssdp, daemon=True).start()
import fausse_samsung; sam, SAM = fausse_samsung.lancer(0)
J = R + '/app/src/main/java/com/thousandlabs/telecommande/'
subprocess.run(['javac', '-nowarn', '-encoding', 'UTF-8', '-d', '/tmp/essai_ecran', J + 'Http.java', J + 'Upnp.java', J + 'Samsung.java', J + 'Decoupe.java', R + '/outils/test_ecran/Essai.java'], check=True, stderr=subprocess.DEVNULL)
r = subprocess.run(['java', '-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-cp', '/tmp/essai_ecran', 'com.thousandlabs.telecommande.Essai', IP, str(sam)], stderr=subprocess.PIPE, text=True); print(r.stderr if r.returncode and 'Exception' in r.stderr else '')

assert ['KEY_VOLUP', 'TEXTE été "x"', 'FIN', 'SOURIS 4 -3', 'URL http://192.168.1.2:8080/'] == SAM[:5], SAM
# ---- Page du grand écran ----
from playwright.sync_api import sync_playwright
from PIL import Image, ImageDraw
E = dict(v=1, vv=1, num=42, liste=[]); ORD = []; V = threading.Condition()
def maj(**k):
    with V: [E.pop(x, None) for x in ('num',) if 'num' not in k]; E.update(k); E['v'] += 1; V.notify_all()
class Tel(http.server.BaseHTTPRequestHandler):
    protocol_version = 'HTTP/1.1'
    def log_message(s, *a): pass
    def rep(s, t, b): s.send_response(200); s.send_header('Content-Type', t); s.send_header('Content-Length', str(len(b))); s.end_headers(); s.wfile.write(b)
    def do_GET(s):
        p = s.path.split('?')[0]; q = dict(urllib.parse.parse_qsl(s.path.partition('?')[2]))
        if p == '/': return s.rep('text/html; charset=utf-8', open(R + '/app/src/main/assets/ecran.html', 'rb').read())
        if p == '/etat':
            with V: V.wait_for(lambda: E['v'] != int(q['v']), 5); b = json.dumps(E).encode()
            return s.rep('application/json', b)
        if p == '/vue':
            i = Image.new('RGB', (int(q['l']), int(q['h'])), 'white'); ImageDraw.Draw(i).text((60, 60), f"Page {E.get('page')} {q['l']}x{q['h']}", fill='black', font_size=90); o = io.BytesIO(); i.save(o, 'JPEG'); return s.rep('image/jpeg', o.getvalue())
        s.rep('text/plain', b'')
    def do_POST(s): d = s.rfile.read(int(s.headers['Content-Length'])).decode(); assert s.headers['X-Sunny'] == '1'; ORD.append(d) if s.path == '/ordre' else 0; s.rep('text/plain', b'')
t = http.server.ThreadingHTTPServer(('127.0.0.1', 0), Tel); threading.Thread(target=t.serve_forever, daemon=True).start(); rate = 0
def v(b, m):
    global rate; print('ok   ' if b else 'RATE ', m); rate |= not b
with sync_playwright() as pw:
    b = pw.chromium.launch(); p = b.new_page(viewport={'width': 1280, 'height': 720}); err = []; p.on('pageerror', lambda e: err.append(str(e))); p.goto(f'http://127.0.0.1:{t.server_port}/'); p.wait_for_timeout(500); p.screenshot(path='/tmp/v/ecran-1.png'); v('42' in p.inner_text('#num'), 'numéro affiché')
    L = [dict(id=1, n='Cours de marketing.pdf', t='pdf', e='ok', p=9), dict(id=2, n='<b>Exposé</b>.pptx', t='pptx', e='ok', p=5), dict(id=3, n='x', t='pdf', e='prepa', p=1)]
    maj(liste=L, item=1, t='pdf', n='Cours', page=1, pages=9, mode='large', z=1, x=.5, y=0, joue=False, pos=0, dur=0, saut=1, vol=-1); p.wait_for_timeout(900); v(p.is_hidden('#attente') and p.locator('img.v').count() == 1, 'page affichée'); p.mouse.move(600, 300); p.wait_for_timeout(300); p.click('#pl'); p.mouse.move(300, 300); p.mouse.down(); p.mouse.move(500, 420, steps=8); p.mouse.move(800, 300, steps=8); p.mouse.up(); p.click('#liste'); p.wait_for_timeout(300); p.screenshot(path='/tmp/v/ecran-2.png')
    v(p.locator('#cote b').count() == 0 and p.locator('#cote button').count() == 2, 'noms de fichiers sans danger, fichier en préparation masqué'); p.click('#cote [data-i="2"]'); p.click('#pl'); p.click('#suiv'); p.mouse.move(900, 300); p.mouse.down(); p.mouse.move(400, 310, steps=5); p.mouse.up(); p.keyboard.press('ArrowLeft'); p.wait_for_timeout(300); v(ORD == ['a=item&id=2', 'a=suivant', 'a=suivant', 'a=precedent'], f'ordres {ORD}')
    f = "(()=>{const c=document.querySelector('#toile'),d=c.getContext('2d').getImageData(0,0,c.width,c.height).data;let n=0;for(let i=3;i<d.length;i+=4)n+=d[i]>0;return n})()"
    v(p.evaluate(f) > 500, 'trait visible'); maj(page=2); p.wait_for_timeout(500); v(p.evaluate(f) == 0, 'trait propre à sa page'); maj(page=1, pt=[.5, .5]); p.wait_for_timeout(500); v(p.evaluate(f) > 500 and p.is_visible('#pt'), 'trait retrouvé, pointeur visible')
    maj(g=5, chef=True, cu=[.3, .4]); p.wait_for_timeout(300); v(p.is_visible('#cu'), 'flèche du pavé'); G = [dict(n=6, t='debut', x=.1, y=.8, c='#1F6FE0'), dict(n=7, t='trait', x=.3, y=.85), dict(n=8, t='fin', x=0, y=0), dict(n=9, t='texte', x=.6, y=.6, s='Bon', id='z', c='#111111'), dict(n=10, t='texte', x=.6, y=.6, s='Bonjour', id='z', c='#111111')]; a = p.evaluate(f); maj(g=10, ge=G); p.wait_for_timeout(400); c = p.evaluate(f); v(c > a + 500, 'trait et texte venus du téléphone'); maj(ge=G); p.wait_for_timeout(300); v(p.evaluate(f) == c, 'gestes jamais rejoués deux fois'); p.screenshot(path='/tmp/v/ecran-3.png')
    z = p.evaluate("(()=>{document.querySelector('#barre').className='';const q=document.querySelector('#suiv').getBoundingClientRect();return[(q.left+q.width/2)/innerWidth,(q.top+q.height/2)/innerHeight]})()"); ORD.clear(); maj(g=11, ge=[dict(n=11, t='clic', x=z[0], y=z[1])]); p.wait_for_timeout(300); maj(g=12, chef=False, ge=[dict(n=12, t='clic', x=z[0], y=z[1])]); p.wait_for_timeout(300); v(ORD == ['a=suivant'], f'clic à distance, par un seul écran {ORD}'); maj(mode='lecture', np=9, pr=1); p.wait_for_timeout(200); v('Lecture' in p.inner_text('#m0') and 'on' in p.get_attribute('#m0', 'class'), 'mode Lecture'); E.pop('ge'); E.pop('cu')
    maj(t='video', item=4, joue=True); p.wait_for_timeout(500); v(p.locator('#attente').is_visible(), 'vidéo illisible expliquée'); maj(num=55); p.wait_for_timeout(300); print('ERREURS', err); rate |= bool(err)
sys.exit(r.returncode or rate)
