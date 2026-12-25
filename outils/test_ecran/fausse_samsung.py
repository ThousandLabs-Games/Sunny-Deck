"""Télé Samsung simulée : description en HTTP, télécommande en WebSocket chiffré. Lancée seule : ports 8001 et 8002, journal dans sortie/samsung.txt."""
import base64, hashlib, http.server, json, os, socket, ssl, struct, subprocess, sys, tempfile, threading, time
def lancer(port, journal=None):
    d = tempfile.mkdtemp(); subprocess.run(['openssl', 'req', '-x509', '-newkey', 'rsa:2048', '-nodes', '-keyout', d + '/k', '-out', d + '/c', '-days', '9', '-subj', '/CN=SmartViewSDK'], check=True, stderr=subprocess.DEVNULL)
    x = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); x.load_cert_chain(d + '/c', d + '/k'); s = socket.socket(); s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1); s.bind(('0.0.0.0', port)); s.listen(9); RECU = []
    def noter(t):
        RECU.append(t)
        if journal: open(journal, 'a').write(t + '\n')
    def client(c):
        try:
            c = x.wrap_socket(c, server_side=True); f = c.makefile('rb'); l = f.readline().decode(); h = {}
            while True:
                z = f.readline().decode().strip()
                if not z: break
                k, _, w = z.partition(':'); h[k.lower()] = w.strip()
            c.sendall(('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ' + base64.b64encode(hashlib.sha1((h['sec-websocket-key'] + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').encode()).digest()).decode() + '\r\n\r\n').encode())
            def env(o): b = json.dumps(o).encode(); c.sendall(bytes([0x81]) + (bytes([len(b)]) if len(b) < 126 else b'\x7e' + struct.pack('>H', len(b))) + b)
            if 'token=non' in l: env({'event': 'ms.channel.unauthorized'}); return
            if 'token=' not in l: time.sleep(.5)
            env({'data': {'clients': [{'attributes': {'name': 'x' * 150}}], 'token': '4242'}, 'event': 'ms.channel.connect'}); c.sendall(b'\x89\x02hi')
            while True:
                a = f.read(2)
                if len(a) < 2: return
                n = a[1] & 127; assert a[1] & 128; n = struct.unpack('>H', f.read(2))[0] if n == 126 else n; m = f.read(4); b = bytes(q ^ m[i & 3] for i, q in enumerate(f.read(n)))
                if a[0] & 15 == 10: assert b == b'hi'; continue
                p = json.loads(b)['params']; t = p.get('TypeOfRemote'); noter(p['DataOfCmd'] if t == 'SendRemoteKey' else 'TEXTE ' + base64.b64decode(p['Cmd']).decode() if t == 'SendInputString' else 'SOURIS %d %d' % (p['Position']['x'], p['Position']['y']) if p.get('Cmd') == 'Move' else 'URL ' + p['data']['metaTag'] if p.get('event') == 'ed.apps.launch' else str(p.get('Cmd', t))) if t != 'SendInputEnd' else noter('FIN')
                if p.get('DataOfCmd') == 'KEY_ENTER': env({'event': 'ms.remote.imeStart', 'data': 'text'})
                if t == 'SendInputString': env({'event': 'ms.remote.imeUpdate', 'data': p['Cmd']})
                if t == 'SendInputEnd': env({'event': 'ms.remote.imeEnd'})
        except Exception as e: noter('ERR ' + repr(e)) if not isinstance(e, (OSError, ssl.SSLError)) else None
    def boucle():
        while True: threading.Thread(target=client, args=(s.accept()[0],), daemon=True).start()
    threading.Thread(target=boucle, daemon=True).start(); return s.getsockname()[1], RECU
class Infos(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def do_GET(s): b = json.dumps({'device': {'name': '[TV] Salon', 'modelName': 'UE49NU7100', 'wifiMac': 'aa:bb:cc:dd:ee:ff', 'TokenAuthSupport': 'true'}, 'version': '2.0.25'}).encode(); s.send_response(200); s.send_header('Content-Length', str(len(b))); s.end_headers(); s.wfile.write(b)
if __name__ == '__main__': lancer(8002, 'sortie/samsung.txt'); http.server.ThreadingHTTPServer(('0.0.0.0', 8001), Infos).serve_forever()
