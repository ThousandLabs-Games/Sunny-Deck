#!/usr/bin/env python3
"""Construit la base de codes (assets/base) depuis Flipper-IRDB (licence CC0).
Usage : construire.py /chemin/Flipper-IRDB /chemin/assets/base
Le dossier _Converted_/CSV est ignoré : ses codes viennent d'irdb (autre licence) et ont perdu leur protocole."""
import sys, os, re, json, zlib, collections, unicodedata
SRC, DST = sys.argv[1], sys.argv[2]
DOSSIERS = {'TVs':'tv','LED_Lighting':'lampe','ACs':'clim','Fans':'ventilo','Projectors':'projecteur','SoundBars':'audio','Audio_and_Video_Receivers':'audio','Speakers':'audio','Blu-Ray':'dvd','Cable_Boxes':'decodeur','Toys':'autre','Heaters':'radiateur','CD_Players':'audio','Cameras':'photo','DVD_Players':'dvd','VCR':'dvd','Streaming_Devices':'boxtv','Car_Multimedia':'voiture','Head_Units':'voiture','Vacuum_Cleaners':'robot','Touchscreen_Displays':'ecran','Air_Purifiers':'purif','Fireplaces':'radiateur','Humidifiers':'humid','Converters':'hdmi','DVB-T':'decodeur','Monitors':'ecran','Multimedia':'boxtv','Consoles':'boxtv','Digital_Signs':'ecran','Videoconferencing':'photo','Picture_Frames':'ecran','CCTV':'photo','Whiteboards':'ecran','TV_Tuner':'decodeur','Laserdisc':'dvd','MiniDisc':'audio','Dust_Collectors':'purif','KVM':'hdmi','KVMs':'hdmi','Bidet':'eau','Window_cleaners':'robot','Clocks':'autre','Computers':'autre','Miscellaneous':'autre'}
MARQUES = {'Unknown':'Sans marque','Brand Unknown':'Sans marque','Lg':'LG','He@D':'HE@D','Harman Hardon':'Harman Kardon','Gree':'Gree','Bouygues':'Bouygues','Hewlett Packard':'HP','Fujitsu General':'Fujitsu','General Electric':'GE','Tv Samsung':'Samsung','Atlas':'Atlas','Phillips':'Philips','Pansonic':'Panasonic','Yahama':'Yamaha'}
SIGLES = set('LG JVC NAD NEC RCA TCL HP AOC BBK BPL JBL SVA SVEN AEG AMC GPX GBC OKI OK O2 SEG TV VU+ VDC UMC MAG GE EVO DK LED ADB CAT DSTV SKY 3M WEN BEKO KEF LSI KLH DCM AMX ADA ADS TDK IBM APC BT CCE'.split())
def marque(s):
    s = re.sub(r'[_\s]+', ' ', s).strip()
    if s.upper() in SIGLES: return s.upper()
    if s.isupper() or s.islower():
        s = ' '.join(w if w.upper() in SIGLES or any(ch.isdigit() for ch in w) else w.capitalize() for w in s.split())
    return MARQUES.get(s, s)

# --- touches : nom d'origine -> identifiant commun
R = [
 ('on_off', r'power|pwr|power toggle|on/?off|power on/?off|on off|standby|stand by|tv power|power/?standby|power key|power button|onoff|toggle power|start/?stop|power_?sleep'),
 ('on', r'power on|on|pwr on|turn on|discrete on|tv on'), ('off', r'power off|off|pwr off|turn off|discrete off|tv off|poweroff|all off'),
 ('vol+', r'vol(ume)? ?(\+|up|plus|u)|v\+|kpplus|tv vol ?\+|master vol ?\+'), ('vol-', r'vol(ume)? ?(-|down|dn|dwn|minus|d)|v-|kpminus|tv vol ?-|master vol ?-'),
 ('muet', r'mute|muting|mute toggle|tv mute|vol mute|sound off'),
 ('ch+', r'ch(annel|an)? ?(\+|up|next|plus)|p\+|pr(og|ogram)? ?(\+|up)|channelup|tv ch ?\+'), ('ch-', r'ch(annel|an)? ?(-|down|dn|dwn|prev|minus)|p-|pr(og|ogram)? ?(-|down)|channeldown|tv ch ?-'),
 ('haut', r'up|up arrow|arrow up|cursor up|cur up|nav up|menu up|dpad up|navigate up|haut'), ('bas', r'down|dn|down arrow|dn arrow|arrow (down|dn)|cursor (down|dn)|cur (down|dn)|nav (down|dn)|menu (down|dn)|dpad down|navigate down'),
 ('gauche', r'left|left arrow|arrow left|cursor left|cur left|nav left|menu left|dpad left|navigate left'), ('droite', r'right|right arrow|arrow right|cursor right|cur right|nav right|menu right|dpad right|navigate right'),
 ('ok', r'ok|enter|select|sel|cursor enter|menu enter|nav ok|center|set|ok/?enter|enter/?ok|menu select|nav select|cur enter'),
 ('menu', r'menu|main menu|menu on|tv menu|system menu'), ('accueil', r'home|smart ?hub|smart|home menu|smart ?home|portal|homepage'), ('retour', r'back|return|prev menu|go back'), ('quitter', r'exit|quit|clear|cancel|esc|menu exit|exit menu'),
 ('source', r'source|input|input source|input select|tv/?video|tv/?av|video source|source select|input/?source|av/?tv|inputs|select input|source/?input|av'),
 ('info', r'info|display|i|disp|information|status|info/?display|osd|on screen'), ('guide', r'guide|epg|tv guide|program guide'), ('liste', r'list|ch(annel)? ?list'),
 ('lecture', r'play|play >|cd play|dvd play'), ('pause', r'pause|still|pause/?still|dvd pause'), ('lecpause', r'play/? ?pause|pause/? ?play|playpause|play pa'), ('stop', r'stop|stop \[\]|cd stop|dvd stop'),
 ('avance', r'fast ?forward|ff|ffwd|f ?fwd|fwd|forward|search >>|scan >>|f srch|fscan|fast ?fo|fast ?fwd|scan fwd|ffw'), ('recul', r'rew(ind)?|fast ?back(ward)?|fbwd|rev|reverse|search <<|scan <<|r srch|rscan|fr|rwd|fast ?ba|fast ?rew(ind)?'),
 ('suiv', r'next|skip >>|track ?\+|f trk|skip ?(fwd|forward|\+|next|up)|next track|chapter ?(\+|next)|track next'), ('prec', r'prev(ious)?|skip <<|track ?-|r trk|skip ?(back|bwd|-|prev|rev|down)|prev(ious)? track|chapter ?(-|prev)|track prev|pre'),
 ('enreg', r'rec(ord)?|record'), ('ejecter', r'eject|open/?close|open|eject ?cd|open close'),
 ('rouge', r'red|a red|f1 red'), ('vert', r'green|b green'), ('jaune', r'yellow|c yellow'), ('bleu', r'blue|d blue'),
 ('ss-titres', r'subtitles?|sub ?t(itle)?|cc|captions?|closed captions?|subt'), ('audio', r'audio|language|lang|mts|audio track|dual|i-ii'), ('texte', r'tele ?text|txt|text|ttx'),
 ('netflix', r'netflix'), ('youtube', r'you ?tube'), ('prime', r'prime( video)?|amazon( prime)?|prime ?video'), ('disney', r'disney ?(\+|plus)?'),
 ('reglages', r'settings?|setup|options?|tools|quick settings?|q\.?menu|quick ?menu'), ('format', r'aspect( ratio)?|wide|format|p\.?size|ratio|picture size|zoom'), ('image', r'picture( mode)?|p\.?mode|image|pic'), ('son', r'sound( mode)?|s\.?mode|eq|equali[sz]er'),
 ('sommeil', r'sleep|sleep timer|night( mode)?'), ('minuterie', r'timer|time|hour|delay|timer set|set timer|timer/?delay'), ('favori', r'fav(ou?rites?)?|favou?rite'), ('radio', r'radio|tv/?radio|fm|tuner'), ('dernier', r'last|recall|last ?ch(annel)?|jump|pre-?ch|prev ch|previous channel|swap'),
 ('hdmi1', r'hdmi ?1'), ('hdmi2', r'hdmi ?2'), ('hdmi3', r'hdmi ?3'), ('hdmi4', r'hdmi ?4'), ('hdmi', r'hdmi'), ('usb', r'usb|media'), ('bluetooth', r'bluetooth|bt|bt pair|pair(ing)?|blue ?tooth'), ('optique', r'opt(ical)?|digital|coax(ial)?'), ('aux', r'aux|aux ?1|line( in)?'), ('cd', r'cd'), ('dvd', r'dvd|bd/?dvd|bd'), ('pc', r'pc|vga|computer|rgb'),
 ('basses+', r'bass ?(\+|up)|sub(woofer)? ?(vol)? ?(\+|up)|woofer ?(\+|up)'), ('basses-', r'bass ?(-|down|dn)|sub(woofer)? ?(vol)? ?(-|down|dn)|woofer ?(-|down)'), ('aigus+', r'treble ?(\+|up)'), ('aigus-', r'treble ?(-|down|dn)'), ('surround', r'surround|surr'),
 ('temp+', r'temp(erature)? ?(\+|up|hi|high|plus)|warmer|heat ?(\+|up)'), ('temp-', r'temp(erature)? ?(-|down|dn|lo|low|minus)|cooler|heat ?(-|down)'),
 ('mode', r'mode'), ('vitesse', r'(fan )?speed|fan|wind( ?speed)?|fan mode|air ?flow|speed set|wind type'), ('vitesse+', r'(fan |wind )?speed ?(\+|up)|fan ?(\+|up)|faster'), ('vitesse-', r'(fan |wind )?speed ?(-|down|dn)|fan ?(-|down|dn)|slower'),
 ('osciller', r'swing|oscillat(e|ion|ing)|osc|swing ?(on|off|ud|lr)?|rotate|rotation|oscil|shake|air direction|louver'), ('ioniseur', r'ion(izer|iser|s)?|anion'), ('turbo', r'turbo|boost|jet|max( cool)?|powerful'), ('eco', r'eco|energy( saver)?|econo(my)?|energy ?sav\w*'),
 ('lumiere', r'light|lamp|light on/?off|led|backlight|light toggle'), ('lum+', r'bright(ness|er)? ?(\+|up)?|light ?(\+|up)|dim ?(\+|up)|lum ?\+'), ('lum-', r'bright(ness)? ?(-|down|dn)|dim(mer)?( ?(-|down|dn))?|light ?(-|down|dn)|dimming|darker'),
 ('blanc', r'white|w'), ('flash', r'flash'), ('strobe', r'strobe'), ('fondu', r'fade'), ('doux', r'smooth'), ('orange', r'orange'), ('rose', r'pink|magenta'), ('violet', r'purple|violet'), ('cyan', r'cyan|aqua|turquoise|light blue'),
 ('froid', r'cool|cold|cool mode|cooling'), ('chaud', r'heat|hot|heat mode|heating|warm'), ('sec', r'dry|dehumidify|dehumid(ifier)?|dh'), ('auto', r'auto( mode)?'), ('bas_v', r'(fan )?(speed )?low|low speed'), ('moyen_v', r'(fan )?(speed )?med(ium)?|mid'), ('haut_v', r'(fan )?(speed )?high|high speed'),
 ('figer', r'freeze'), ('noir', r'blank|av mute|a/?v ?mute|video mute|hide|shutter ?close'), ('keyst+', r'keystone ?(\+|up)'), ('keyst-', r'keystone ?(-|down|dn)'), ('zoom+', r'zoom ?(\+|in|up)|zm\+|tele'), ('zoom-', r'zoom ?(-|out|down)|zm-|wide zoom'), ('focus+', r'focus ?(\+|up|near|in)'), ('focus-', r'focus ?(-|down|far|out)'),
 ('declencher', r'shutter|photo|snap(shot)?|shoot|trigger|take (photo|picture)|release|capture|shutter now'), ('decl2s', r'shutter ?2s?|2s( delay)?|shutter 2 ?sec'), ('nettoyer', r'clean|start clean\w*|auto ?clean'), ('base', r'dock|charge|go home|home dock|recharge|base'), ('spot', r'spot( clean)?'),
 ('repeter', r'repeat'), ('aleatoire', r'random|shuffle|rand'), ('monter', r'raise|open blinds?|up/?open'), ('titre', r'title|top ?menu|disc ?menu|popup( menu)?'),
]
RX = [(k, re.compile('(?:%s)$' % p)) for k, p in R]
def touche(n):
    n0 = n.strip(); n = n0.lower().replace('_', ' ').replace('-->', '').strip(); n = re.sub(r'\s+', ' ', n)
    n = re.sub(r'^(key|btn|button|num|digit|number)[ _]?(?=\S)', '', n)
    if re.fullmatch(r'\d', n): return n
    if re.fullmatch(r'(?:unknown.*|btn.*|test\d*|\?+|x|reserved|not used|unused|none|)', n): return None
    for m in (n, n.replace('-', ' ').strip() if len(n) > 2 and not n.endswith('-') else n):
        for k, r in RX:
            if r.match(m): return k
    t = re.sub(r'\s+', ' ', n0.replace('_', ' ')).strip()[:22]
    if len(t) > 3 and (t.isupper() or t.islower()): t = t.capitalize()
    return '=' + t if re.search(r'\w', t) else None

# --- signaux
PROTO = {'NEC':'N','NECext':'E','NEC42':'M','Samsung32':'S','RC5':'5','RC5X':'X','RC6':'6','SIRC':'Y','SIRC15':'F','SIRC20':'V','Kaseikyo':'K','RCA':'A','Pioneer':'P'}
def h(s): return int.from_bytes(bytes(int(x, 16) for x in s.split()), 'little')
def pres(a, b, t=.25): return abs(a - b) <= b * t + 60
def raw(freq, d):
    if len(d) < 12 or min(d) <= 0: return None
    if len(d) % 2 == 0: d = d[:-1]
    # NEC / Samsung en brut -> forme courte
    if len(d) >= 67 and pres(d[0], 9000) and pres(d[1], 4500) or len(d) >= 67 and pres(d[0], 4500) and pres(d[1], 4500):
        v = 0; bon = True
        for i in range(32):
            m, s = d[2 + 2*i], d[3 + 2*i]
            if not 350 < m < 800: bon = False; break
            if 1200 < s < 2000: v |= 1 << i
            elif not 300 < s < 850: bon = False; break
        if bon and (len(d) == 67 or d[67] > 5000):
            a, c = v & 0xFFFF, v >> 16
            if pres(d[0], 9000): return 'E%x,%x' % (a, c)
            if (a & 255) == (a >> 8) and (c & 255) ^ (c >> 8) == 255: return 'S%x,%x' % (a & 255, c & 255)
    # une seule trame si les trames se répètent à l'identique
    c = [i for i, x in enumerate(d) if i % 2 and x > 9000]
    if c:
        n = c[0] + 1; blocs = [d[i:i+n-1] for i in range(0, len(d), n)]
        if len(blocs) > 2 and all(len(b) == n-1 and all(pres(x, y) for x, y in zip(b, blocs[0])) for b in blocs): d = d[:2*n-1]
    if len(d) < 11: return None
    # durées regroupées
    tri = sorted(d); grp = []; g = [tri[0]]
    for x in tri[1:]:
        if x <= g[0] * 1.22 + 25: g.append(x)
        else: grp.append(g); g = [x]
    grp.append(g)
    if len(grp) > 36: return None
    while sum(d) > 1900000 or len(d) > 1000:
        c = [i for i, x in enumerate(d) if i % 2 and x > 9000]
        if not c: return None
        d = d[:c[-1]]
    val = [sum(g) // len(g) for g in grp]; bornes = [g[-1] for g in grp]
    idx = [next(i for i, b in enumerate(bornes) if x <= b) for x in d]
    util = sorted(set(idx)); al = '0123456789abcdefghijklmnopqrstuvwxyz'
    return 'R%d,%s,%s' % (round(freq / 100), '.'.join(str(val[i]) for i in util), ''.join(al[util.index(i)] for i in idx))
def lire(p):
    out = []; cur = {}
    def fin():
        if 'name' not in cur: return
        try:
            if cur.get('type') == 'parsed' and cur['protocol'] in PROTO:
                pr, a, c = cur['protocol'], h(cur['address']), h(cur['command'])
                if pr == 'NEC': a &= 255; c &= 255; s = 'E%x,%x' % (a | (~a & 255) << 8, c | (~c & 255) << 8)
                elif pr == 'NECext':
                    if c >> 8 == 0: return
                    s = 'E%x,%x' % (a & 0xFFFF, c & 0xFFFF)
                else: s = '%s%x,%x' % (PROTO[pr], a, c)
            elif cur.get('type') == 'raw': s = raw(int(float(cur.get('frequency', 38000))), [abs(int(x)) for x in cur['data'].split()])
            else: return
            if s: out.append((cur['name'], s))
        except (ValueError, KeyError): pass
    for l in open(p, encoding='utf-8', errors='replace'):
        l = l.strip()
        if l.startswith('#') or ':' not in l: continue
        k, v = l.split(':', 1); k = k.strip().lower(); v = v.strip()
        if k == 'name': fin(); cur = {'name': v}
        elif k in ('type', 'protocol', 'address', 'command', 'frequency', 'data'): cur[k] = v
    fin(); return out

def deviner(nom, ks):
    n = nom.lower().replace('_', ' ')
    M = [('clim', r'air ?con|\bac\b|clim'), ('projecteur', r'proj|beamer|\bpj'), ('robot', r'navibot|roomba'), ('dvd', r'dvd|\bvcr|blu|\bbd|laser ?disc'), ('decodeur', r'\bsat|satel|cable|pvr|dvr|\bstb|receiver hd|dish|dsb|dct|4dtv|skybox|set.?top|dvb|decod|tnt'), ('hdmi', r'switch|matrix|hdmi|scaler'), ('photo', r'camera|camcorder|webcam'), ('lampe', r'light|lamp|\bled'), ('eau', r'water|heater'), ('rideau', r'blind|curtain|screen|shade|drape'), ('ventilo', r'\bfan'), ('boxtv', r'media ?player|roku|apple ?tv|mce|htpc|xbox|playstation|ps[23]'), ('audio', r'amp|receiver|audio|hifi|\bcd|tuner|soundbar|\bdock|speaker|preamp|\bav[rc]|tape|sound'), ('tv', r'\btv|tv\b|plasma|lcd|hdtv|television')]
    for c, r in M:
        if re.search(r, n): return c
    k = set(ks); low = ' '.join(ks).lower()
    if {'temp+', 'temp-'} <= k: return 'clim'
    if k & {'keyst+', 'keyst-'} or ('figer' in k and 'noir' in k): return 'projecteur'
    if 'ejecter' in k and ({'lecture'} & k or 'lecpause' in k): return 'dvd'
    if 'blanc' in k and ('flash' in k or 'strobe' in k): return 'lampe'
    if 'phono' in low or 'tape' in low or 'dsp' in low or ('surround' in k and 'ch+' not in k): return 'audio'
    if 'ch+' in k and 'guide' in k and not k & {'format', 'image', 'son', 'hdmi1'}: return 'decodeur'
    if 'ch+' in k and k & {'source', 'format', 'image', 'son', 'sommeil'}: return 'tv'
    if 'vol+' in k and 'ch+' not in k and k & {'cd', 'aux', 'radio', 'optique', 'bluetooth'}: return 'audio'
    if 'ch+' in k: return 'decodeur'
    if 'lecture' in k and 'vol+' not in k: return 'dvd'
    if 'lecture' in k or 'lecpause' in k: return 'boxtv'
    if 'declencher' in k: return 'photo'
    return 'autre'

tout = []; perdus = 0
for r, ds, fs in os.walk(SRC):
    ds.sort(); rel = os.path.relpath(r, SRC).split(os.sep)
    if rel[0].startswith('.git') or rel[:2] == ['_Converted_', 'CSV'] or rel[0] == 'Universal_TV_Remotes': continue
    for f in sorted(fs):
        if not f.endswith('.ir'): continue
        s = lire(os.path.join(r, f)); b = {}
        for n, sig in s:
            k = touche(n)
            if k is None: continue
            if k in b and b[k] != sig:
                i = 2
                base = k if k[0] == '=' else '=' + re.sub(r'\s+', ' ', n.replace('_', ' ')).strip()[:20]
                while '%s %d' % (base, i) in b: i += 1
                k = base if k[0] != '=' and base not in b else '%s %d' % (base, i)
            b[k] = sig
        coul = {'=R':'rouge','=G':'vert','=B':'bleu','=Y':'jaune'}
        if sum(x in b for x in coul) >= 3:
            b = {(coul[x] if x in coul and coul[x] not in b else x): y for x, y in b.items()}
        if not b: perdus += 1; continue
        nom = f[:-3]
        if rel[0] == '_Converted_':
            if len(rel) < 4: continue
            m = marque(rel[3]); cat = deviner(nom + ' ' + ' '.join(rel[3:4] if re.search(r'proj', rel[3], re.I) else []), list(b)); poids = 1
        else:
            if rel[0] not in DOSSIERS or 'CAME' in rel: continue
            cat = DOSSIERS[rel[0]]; poids = 3
            if len(rel) > 1: m = marque(rel[1])
            else: m = marque(re.split(r'[_ ]', nom)[0])
            if rel[0] == 'Miscellaneous':
                g = deviner(nom + ' ' + rel[-1], list(b)); cat = {'tv':'autre','decodeur':'autre'}.get(g, g)
                if re.search(r'hood|haube', '/'.join(rel) + nom, re.I): cat = 'autre'
            if re.search('shades|curtain$', nom, re.I) and rel[0] == 'Miscellaneous': cat = 'rideau'
            if re.search('air_curtain', nom, re.I): cat = 'radiateur'
        mod = re.sub(r'[_\s]+', ' ', nom).strip(); mod = re.sub('^' + re.escape(m) + r'\b\s*', '', mod, flags=re.I).strip(' -') or 'Standard'
        tout.append([cat, m, mod[:40], b, poids])

# doublons : même marque et catégorie, touches incluses dans une autre
par = collections.defaultdict(list)
for t in tout: par[t[0], t[1].lower()].append(t)
base = collections.defaultdict(dict); nb = 0; types = collections.Counter()
for (cat, _), l in sorted(par.items()):
    l.sort(key=lambda t: -len(t[3])); garde = []
    for t in l:
        v = set(t[3].values()); double = False
        for g in garde:
            if v <= g[5]: g[4] += t[4]; double = True; break
        if not double: garde.append(t + [v])
    garde.sort(key=lambda t: (-t[4], -len(t[3])))
    noms = collections.Counter(t[1] for t in l); m = noms.most_common(1)[0][0]
    base[cat][m] = [[t[2], t[3]] for t in garde]; nb += len(garde)
    for t in garde: types.update(s[0] for s in t[3].values())
os.makedirs(DST, exist_ok=True)
for f in os.listdir(DST): os.remove(os.path.join(DST, f))
index = {}; scan = {}; tot = 0
for cat, ms in base.items():
    lst = []; blob = b''
    # essai « marque inconnue » : codes de marche/arrêt différents, du plus répandu au plus rare
    vu = collections.defaultdict(list)
    for m in ms:
        for mod, t in ms[m]:
            c = t.get('on_off') or t.get('on') or t.get('off')
            if c: vu[c].append((len(t), m, mod))
    ordre = sorted(vu.items(), key=lambda x: -len({y[1] for y in x[1]}) * 100 - len(x[1]))[:200]
    scan[cat] = [[c, *max(v)[1:]] for c, v in ordre]
    for m in sorted(ms, key=str.lower):
        z = zlib.compress(json.dumps(ms[m], ensure_ascii=False, separators=(',', ':')).encode(), 9)
        lst.append([m, len(ms[m]), len(blob), len(z)]); blob += z
    open(os.path.join(DST, cat + '.bin'), 'wb').write(blob); tot += len(blob); index[cat] = lst
json.dump(index, open(os.path.join(DST, 'index.json'), 'w'), ensure_ascii=False, separators=(',', ':'))
json.dump(scan, open(os.path.join(DST, 'essais.json'), 'w'), ensure_ascii=False, separators=(',', ':'))
print(nb, 'télécommandes ;', len({m.lower() for c in index.values() for m, *_ in c}), 'marques ;', tot // 1024, 'Ko ;', perdus, 'fichiers vides')
for c in index: print(' ', c, len(index[c]), 'marques', sum(x[1] for x in index[c]))
print(types)
if '-v' in sys.argv:
    c = collections.Counter(k for cat in base.values() for r in cat.values() for x in r for k in x[1]); print([x for x in c.most_common(420) if x[0][0] == '='][:200])
    print([(m, x[0]) for m, r in base['autre'].items() for x in r][:150]); 
