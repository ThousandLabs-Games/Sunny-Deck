#!/usr/bin/env python3
"""Ouvre la page dans Chromium (sans téléphone) et parcourt les écrans. Images dans /tmp/v."""
import os, json, zlib, sys, subprocess
from playwright.sync_api import sync_playwright
R = os.path.dirname(os.path.dirname(os.path.abspath(__file__))) + '/app/src/main/assets/'; os.makedirs('/tmp/v', exist_ok=True)
MEM = {'s': '{}'}; ENV = []; ERR = []
def marque(c, o, n): return zlib.decompress(open(R + 'base/%s.bin' % c, 'rb').read()[o:o+n]).decode()
FCT = {(15, -1): '17,30|13420|0134|0|0|tlns', (44, -1): '16,30|13420|0134|0134|01245|qtfs'}
MOCK = """window.A={};for(const [k,v] of Object.entries({ir:true,version:'3.0.1',nuit:%s}))A[k]=()=>v;A.majEtat=()=>JSON.stringify(window.MAJ||{l:[]});for(const k of ['majVerifier','majInstaller','eveil','barres','volume','ouvrir','importer','sauver','vibrer'])A[k]=()=>{};
window.JOURNAL=[];A.lire=()=>window.MEM||'{}';A.ecrire=s=>{window.MEM=s};A.fichier=n=>window.F[n];A.marque=(c,o,n)=>window.M(c,o,n);A.fonctions=(p,m)=>p==15?'17,30|13420|0134|0|0|tlns':'16,30|13420|0134|0134|01245|qtfs';
A.envoyer=(p,r)=>{JOURNAL.push(p);const x=JSON.parse(p);if(x.clim){const e=JSON.parse(MEM);e.appareils.find(a=>a.id==x.a).clim.etat=x.clim;MEM=JSON.stringify(e);setTimeout(()=>recharger(),5)}};
window.M=(c,o,n)=>window.BM[c+o];"""
def page(b, nuit=False):
    p = b.new_page(viewport={'width': 360, 'height': 780}, device_scale_factor=1.5); p.on('pageerror', lambda e: ERR.append(str(e))); p.on('console', lambda m: ERR.append(m.text) if m.type == 'error' else None)
    F = {n: open(R + 'base/' + n).read() for n in ('index.json', 'clims.json', 'essais.json')}; ix = json.loads(F['index.json']); BM = {c + str(x[2]): marque(c, x[2], x[3]) for c in ix for x in ix[c]}
    open('/tmp/v/mock.js', 'w').write(MOCK % ('true' if nuit else 'false') + 'window.F=' + json.dumps(F) + ';window.BM=' + json.dumps(BM)); p.add_init_script(path='/tmp/v/mock.js'); p.goto('file://' + R + 'index.html'); return p
with sync_playwright() as pw:
    b = pw.chromium.launch(); p = page(b); n = [0]
    def ph(t): n[0] += 1; p.wait_for_timeout(120); p.screenshot(path='/tmp/v/%02d-%s.png' % (n[0], t))
    ph('vide'); p.click('#aj'); ph('types'); p.click('[data-c=tv]'); p.fill('#q', 'sams'); ph('marques'); p.click('#l button'); p.click('#go'); ph('essai'); p.click('#ok'); p.click('#okk'); p.wait_for_timeout(100); ph('tv')
    p.click('[data-k="vol+"]'); p.click('[data-k=muet]'); print('TV', p.evaluate('JOURNAL.slice(-3)'))
    p.click('[data-retour]'); p.click('#aj'); p.click('[data-c=clim]'); p.fill('#q', 'carrier'); p.click('#l button'); p.click('#go'); p.click('#ok'); p.click('#v1'); ph('verif'); p.click('#oui'); p.click('#okk'); p.wait_for_timeout(100); ph('clim')
    p.click('[data-d="1"]'); p.click('[data-d="1"]'); p.wait_for_timeout(500); p.click('[data-r="3:4"]'); p.wait_for_timeout(60); p.click('[data-t="7"]'); p.wait_for_timeout(60); print('CLIM', p.evaluate('JOURNAL.slice(-5)')); ph('clim2')
    p.click('[data-p="0"]'); p.wait_for_timeout(60); p.locator('[data-p="0"]').click(delay=700); p.click('#feuille [data-i="0"]'); p.click('#okk')
    p.click('[data-retour]'); p.click('#aj'); p.click('[data-c=ventilo]'); p.click('#inc'); p.click('#go'); p.click('#no'); p.click('#ok'); p.click('#okk'); p.wait_for_timeout(100); ph('ventilo'); p.click('[data-retour]')
    p.click('#aj'); p.click('[data-c=lampe]'); p.click('#inc'); p.click('#ok'); p.click('#okk'); p.wait_for_timeout(100); ph('lampe'); p.click('[data-retour]'); ph('accueil')
    p.click('[data-o=sequences]'); p.click('#n'); p.click('#okk'); p.click('#aj'); p.click('#feuille [data-i="0"]'); p.click('#feuille [data-i="0"]'); p.click('#aj'); p.click('#feuille [data-i="1"]'); p.click('#feuille [data-i="0"]'); ph('sequence'); p.click('#jo'); print('SEQ', p.evaluate('JOURNAL.slice(-1)')); p.click('[data-retour]')
    p.click('[data-o=programmes]'); p.click('#n'); p.click('#feuille [data-i="0"]'); ph('prog-ed'); p.click('#okk'); ph('programmes'); p.click('[data-o=guide]'); p.click('summary'); ph('guide'); print('ETAT', p.evaluate('MEM')[:200], '...'); print(p.evaluate('JSON.parse(MEM).favoris'), p.evaluate('JSON.parse(MEM).programmes'))
    # toutes les télécommandes s'affichent sans erreur ni débordement
    print('RENDU', p.evaluate("""()=>{let n=0,mauvais=[];for(const c in idx())for(const m of idx()[c])for(const t of lireMarque(c,m)){E.appareils=[{id:'x',cat:c,nom:'X',marque:m[0],t:t[1]}];if(n++%9==0){pile=[{v:'accueil'},{v:'tele',id:'x'}];dessiner();const nb=new Set([...document.querySelectorAll('#vue [data-k]')].map(b=>b.dataset.k)).size;if(nb!=Object.keys(t[1]).length)mauvais.push([c,m[0],t[0],nb,Object.keys(t[1]).length]);if(vue.scrollWidth>vue.clientWidth)mauvais.push(['large',c,m[0],t[0]])}}return[n,mauvais.length,mauvais.slice(0,8)]}"""))
    print('IMPORT', p.evaluate("lireIr('Filetype: IR signals file\\nVersion: 1\\n#\\nname: Power\\ntype: parsed\\nprotocol: NEC\\naddress: 04 00 00 00\\ncommand: 08 00 00 00\\n#\\nname: Foo\\ntype: raw\\nfrequency: 38000\\nduty_cycle: 0.33\\ndata: 9000 4500 560 560 560 1690 560 560 560 1690 560\\n')"))
    p = page(b, True); p.evaluate("E.appareils=[{id:'x',cat:'clim',nom:'Clim Haier',marque:'Haier',t:{},clim:{p:44,m:-1,f:A.fonctions(44,-1),etat:'1,1,48,0,-1,-1,0,1,0,0,0,0,0,0'}}];garder();ouvrirAp('x')"); ph('nuit')
    b.close(); print('ERREURS', ERR)
os.system("cd /tmp/v && rm -f planche*.png && montage [0-9]*.png -tile 6x -geometry 330x+6+6 planche.png")
