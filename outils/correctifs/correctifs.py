#!/usr/bin/env python3
"""Catalogue des applis Android Thousand Labs et correctifs de mise à jour, pour l'onglet « Applis ».

Lancé par .github/workflows/catalogue.yml. Parcourt les dépôts publics de ThousandLabs et ThousandLabs-Games,
garde ceux dont la dernière version publiée contient un .apk, et dépose dans la version « correctifs »
de Sunny Deck : correctifs.json (le catalogue) et, pour chaque appli, un petit fichier par ancienne version.

Format d'un correctif (.sdp), compressé en gzip : « SDP1 », puis des ordres jusqu'à l'octet 0.
  1, début (8 octets), longueur (8 octets) : recopier ce morceau de l'ancien APK installé ;
  2, longueur (4 octets), octets : ajouter ces octets.
Le téléphone reconstruit ainsi le nouvel APK à l'octet près (même empreinte SHA-256 que celui publié).
Côté téléphone : Correctif.java.

Usage local : correctifs.py essai ANCIEN.apk NOUVEAU.apk
"""
import base64, gzip, hashlib, json, os, re, struct, subprocess, sys, tempfile, urllib.request, zipfile

ORGS = ["ThousandLabs", "ThousandLabs-Games"]
ICI = "ThousandLabs-Games/Sunny-Deck"
ETIQUETTE = "correctifs"
ANCIENNES = 3          # correctifs depuis les 3 versions précédentes
GAIN_MINI = 0.7        # un correctif plus gros que 70 % de l'APK ne sert à rien
RACINES = {"ThousandLabs-Games/Atlas-Telechargement": "Atlas.apk"}  # applis sans « version » GitHub : l'APK est à la racine du dépôt


# ---------- Correctifs ----------
def morceaux(chemin):
    """(début, fin, crc, taille compressée) des données de chaque fichier de l'APK, dans l'ordre du fichier."""
    r = []
    with open(chemin, "rb") as f, zipfile.ZipFile(chemin) as z:
        for i in z.infolist():
            f.seek(i.header_offset); h = f.read(30)
            if h[:4] != b"PK\x03\x04": continue
            n, e = struct.unpack("<HH", h[26:30]); d = i.header_offset + 30 + n + e
            r.append((d, d + i.compress_size, i.CRC, i.compress_size))
    return sorted(r)


def faire(ancien, nouveau):
    va = open(ancien, "rb").read(); vn = open(nouveau, "rb").read()
    index = {}
    for d, f, crc, t in morceaux(ancien): index.setdefault((crc, t), []).append(d)
    ordres = []  # (1, début, longueur) ou (2, octets)
    def ajouter(b):
        if not b: return
        if ordres and ordres[-1][0] == 2: ordres[-1] = (2, ordres[-1][1] + b)
        else: ordres.append((2, b))
    pos = 0
    for d, f, crc, t in morceaux(nouveau):
        if d < pos: continue
        trouve = next((o for o in index.get((crc, t), []) if t and va[o:o + t] == vn[d:f]), None)
        if trouve is None: continue
        ajouter(vn[pos:d])
        if ordres and ordres[-1][0] == 1 and ordres[-1][1] + ordres[-1][2] == trouve: ordres[-1] = (1, ordres[-1][1], ordres[-1][2] + t)
        else: ordres.append((1, trouve, t))
        pos = f
    ajouter(vn[pos:])
    s = bytearray(b"SDP1")
    for o in ordres:
        if o[0] == 1: s += struct.pack(">BQQ", 1, o[1], o[2])
        else:
            b = o[1]
            for k in range(0, len(b), 1 << 30): s += struct.pack(">BI", 2, len(b[k:k + (1 << 30)])) + b[k:k + (1 << 30)]
    s += b"\x00"
    sortie = gzip.compress(bytes(s), 9, mtime=0)
    if appliquer(va, sortie) != vn: raise RuntimeError("correctif faux")
    return sortie


def appliquer(va, correctif):
    s = gzip.decompress(correctif); assert s[:4] == b"SDP1"; i = 4; o = bytearray()
    while True:
        t = s[i]; i += 1
        if t == 0: return bytes(o)
        if t == 1: d, n = struct.unpack(">QQ", s[i:i + 16]); i += 16; o += va[d:d + n]
        elif t == 2: (n,) = struct.unpack(">I", s[i:i + 4]); i += 4; o += s[i:i + n]; i += n
        else: raise ValueError("format")


# ---------- GitHub ----------
def api(chemin):
    q = urllib.request.Request("https://api.github.com/" + chemin, headers={"Authorization": "Bearer " + os.environ.get("GH_TOKEN", ""), "Accept": "application/vnd.github+json", "User-Agent": "Sunny-Deck"})
    with urllib.request.urlopen(q, timeout=60) as r: return json.load(r)


def telecharger(url, chemin):
    q = urllib.request.Request(url, headers={"User-Agent": "Sunny-Deck"})
    with urllib.request.urlopen(q, timeout=300) as r, open(chemin, "wb") as f:
        while True:
            b = r.read(1 << 20)
            if not b: break
            f.write(b)


def sha(chemin):
    h = hashlib.sha256()
    with open(chemin, "rb") as f:
        for b in iter(lambda: f.read(1 << 20), b""): h.update(b)
    return h.hexdigest()


def gh(*a): return subprocess.run(["gh", *a, "-R", ICI], capture_output=True, text=True)


def aapt2():
    racine = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or "/usr/local/lib/android/sdk"
    bt = os.path.join(racine, "build-tools")
    v = sorted(os.listdir(bt), key=lambda x: [int(n) if n.isdigit() else 0 for n in re.split(r"[.-]", x)])
    return os.path.join(bt, v[-1], "aapt2")


def fiche(apk):
    t = subprocess.run([aapt2(), "dump", "badging", apk], capture_output=True, text=True).stdout
    m = re.search(r"package: name='([^']+)' versionCode='(\d+)' versionName='([^']*)'", t)
    if not m: return None
    nom = (re.search(r"application-label(?:-fr)?:'([^']*)'", t) or re.search(r"application: label='([^']*)'", t))
    # xxhdpi (environ 144 px) suffit et reste léger ; sinon la plus grande disponible
    icones = sorted(((int(d), c) for d, c in re.findall(r"application-icon-(\d+):'([^']+)'", t) if not c.endswith(".xml") and int(d) < 65534), key=lambda x: (x[0] < 320, x[0] if x[0] >= 320 else -x[0]))
    icone = ""
    with zipfile.ZipFile(apk) as z:
        for _, c in icones:
            try: b = z.read(c)
            except KeyError: continue
            if len(b) < 60000: icone = ("data:image/webp;base64," if c.endswith(".webp") else "data:image/png;base64,") + base64.b64encode(b).decode(); break
    if not icone:
        try: icone = adaptative(apk, [c for d, c in re.findall(r"application-icon-(\d+):'([^']+)'", t) if c.endswith(".xml")])
        except Exception as e: print("icône :", e)
    return {"p": m[1], "code": int(m[2]), "vn": m[3], "n": nom[1] if nom else "", "ic": icone}


DENSITES = {"xxxhdpi": 6, "xxhdpi": 5, "xhdpi": 4, "hdpi": 3, "mdpi": 2, "nodpi": 1}
def adaptative(apk, xmls):
    """Icône adaptative (fond + premier plan en images) : assemblée en PNG arrondi de 144 px. Premier plan dessiné en vecteur : pas d'icône."""
    if not xmls: return ""
    fichiers, couleurs, cle = {}, {}, None
    for l in subprocess.run([aapt2(), "dump", "resources", apk], capture_output=True, text=True).stdout.splitlines():
        m = re.match(r"\s*resource (0x[0-9a-f]+) ", l)
        if m: cle = int(m[1], 16); continue
        m = re.match(r"\s*\(([^)]*)\) \(file\) (\S+)", l)
        if m and cle is not None: fichiers.setdefault(cle, []).append((max([v for k, v in DENSITES.items() if k in m[1]] or [0]), m[2])); continue
        m = re.match(r"\s*\([^)]*\) #([0-9a-f]{6,8})\b", l)
        if m and cle is not None: couleurs.setdefault(cle, m[1])
    def refs(chemin):
        r, el = {}, ""
        for l in subprocess.run([aapt2(), "dump", "xmltree", "--file", chemin, apk], capture_output=True, text=True).stdout.splitlines():
            m = re.match(r"\s*E: (\S+)", l)
            if m: el = m[1]; continue
            m = re.search(r":(?:drawable|src)\(0x[0-9a-f]+\)=@(0x[0-9a-f]+)", l)
            if m: r.setdefault(el, int(m[1], 16))
        return r
    def arbre(chemin):
        """Arbre d'un XML compilé : [(profondeur, élément, {attribut: valeur})]."""
        r = []
        for l in subprocess.run([aapt2(), "dump", "xmltree", "--file", chemin, apk], capture_output=True, text=True).stdout.splitlines():
            m = re.match(r"(\s*)E: (\S+)", l)
            if m: r.append((len(m[1]), m[2], {})); continue
            m = re.match(r'\s*A: (?:\S*:)?([A-Za-z]+)\(0x[0-9a-f]+\)=("[^"]*"|\S+)', l)
            if m and r: v = m[2]; r[-1][2][m[1]] = v[1:-1] if v.startswith('"') else v
        return r
    def couleur(v, z):
        if not v: return None
        if v.startswith("@0x"):
            i = int(v[1:], 16)
            if i in couleurs: return "#" + couleurs[i]
            c = max(fichiers.get(i, []), default=None)
            if c and c[1].endswith(".xml"):
                for _, el, at in arbre(c[1]):
                    for k in ("startColor", "color", "centerColor"):
                        if k in at: return couleur(at[k], z)
            return None
        return "#" + v[1:] if v.startswith("#") else None
    def peinture(v, z):
        c = couleur(v, z)
        if not c: return "none", 1.0
        h = c[1:]; h = h if len(h) == 8 else "ff" + h[-6:]
        return "#" + h[2:], int(h[:2], 16) / 255
    def num(v, d=0.0):
        try: return float(re.sub(r"[a-z%]+$", "", v))
        except Exception: return d
    def svg_vecteur(chemin, z):
        t = arbre(chemin)
        if not t or t[0][1] != "vector": return None
        vw, vh = num(t[0][2].get("viewportWidth", "108")), num(t[0][2].get("viewportHeight", "108")); o, pile = [], []
        for prof, el, at in t[1:]:
            while pile and pile[-1] >= prof: o.append("</g>"); pile.pop()
            if el == "group":
                px, py = num(at.get("pivotX", "0")), num(at.get("pivotY", "0"))
                o.append(f'<g transform="translate({num(at.get("translateX","0"))+px},{num(at.get("translateY","0"))+py}) rotate({num(at.get("rotation","0"))}) scale({num(at.get("scaleX","1"),1)},{num(at.get("scaleY","1"),1)}) translate({-px},{-py})">'); pile.append(prof)
            elif el == "clip-path" and at.get("pathData"):
                n = f"c{len(o)}"; o.append(f'<clipPath id="{n}"><path d="{esc(at["pathData"])}"/></clipPath><g clip-path="url(#{n})">'); pile.append(prof - 1)
            elif el == "path" and at.get("pathData"):
                f, fa = peinture(at.get("fillColor"), z); k, ka = peinture(at.get("strokeColor"), z)
                fa *= num(at.get("fillAlpha", "1"), 1); ka *= num(at.get("strokeAlpha", "1"), 1)
                regle = "evenodd" if at.get("fillType") in ("1", "evenOdd") else "nonzero"
                o.append(f'<path d="{esc(at["pathData"])}" fill="{f}" fill-opacity="{fa:.3f}" fill-rule="{regle}" stroke="{k}" stroke-opacity="{ka:.3f}" stroke-width="{num(at.get("strokeWidth","0"))}"/>')
        o += ["</g>"] * len(pile)
        return vw, vh, "".join(o)
    def calque(i, z, prof=0):
        """(« couleur », valeur), (« image », data:...) ou (« svg », (vw, vh, contenu))."""
        if i is None: return None
        if i in couleurs: return ("couleur", "#" + couleurs[i][-6:])
        c = max(fichiers.get(i, []), default=None)
        if not c: return None
        if c[1].endswith(".xml"):
            v = svg_vecteur(c[1], z)
            if v: return ("svg", v)
            if prof > 1: return None
            r = refs(c[1]); return calque(next(iter(r.values()), None), z, prof + 1)
        b = z.read(c[1]); return ("image", ("data:image/webp;base64," if c[1].endswith(".webp") else "data:image/png;base64,") + base64.b64encode(b).decode())
    def dessin(x):
        if not x: return ""
        if x[0] == "couleur": return f'<rect width="108" height="108" fill="{x[1]}"/>'
        if x[0] == "image": return f'<image width="108" height="108" href="{x[1]}" preserveAspectRatio="xMidYMid slice"/>'
        vw, vh, c = x[1]; return f'<svg width="108" height="108" viewBox="0 0 {vw} {vh}">{c}</svg>'
    with zipfile.ZipFile(apk) as z:
        r = refs(xmls[0]); fg = calque(r.get("foreground"), z); bg = calque(r.get("background"), z) or ("couleur", "#ffffff")
        if not fg: return ""
        svg = f'<svg xmlns="http://www.w3.org/2000/svg" width="144" height="144" viewBox="18 18 72 72"><clipPath id="arrondi"><rect x="18" y="18" width="72" height="72" rx="16"/></clipPath><g clip-path="url(#arrondi)">{dessin(bg)}{dessin(fg)}</g></svg>'
    png = raster(svg)
    return "data:image/png;base64," + base64.b64encode(png).decode() if png else ""


def esc(t): return t.replace("&", "&amp;").replace('"', "&quot;").replace("<", "&lt;")


def raster(svg):
    try:
        import cairosvg; return cairosvg.svg2png(bytestring=svg.encode(), output_width=144, output_height=144)
    except Exception as e: print("cairosvg :", e)
    try: return subprocess.run(["rsvg-convert", "-w", "144", "-h", "144"], input=svg.encode(), capture_output=True, check=True).stdout
    except Exception as e: print("rsvg-convert :", e); return b""


def triple(tag, code):
    t = tag.lstrip("v").split(".")
    return len(t) == 3 and all(x.isdigit() for x in t) and int(t[0]) * 10000 + int(t[1]) * 100 + int(t[2]) == code


def apk_de(version):
    for x in version.get("assets", []):
        if x["name"].endswith(".apk"): return x
    return None


def racine(d, fichier):
    """Les envois d'un APK posé à la racine, présentés comme des versions. Le lien vise un envoi précis : il ne change plus."""
    r = []
    for c in api(f"repos/{d}/commits?path={fichier}&per_page={ANCIENNES + 1}"):
        u = f"https://raw.githubusercontent.com/{d}/{c['sha']}/{fichier}"
        r.append({"tag_name": c["sha"][:12], "draft": False, "prerelease": False, "body": "", "racine": True, "assets": [{"name": fichier, "browser_download_url": u}]})
    return r


def nouveautes(d, commit):
    try:
        q = urllib.request.Request(f"https://raw.githubusercontent.com/{d}/{commit}/README.md", headers={"User-Agent": "Sunny-Deck"})
        with urllib.request.urlopen(q, timeout=60) as r: t = r.read(200000).decode("utf8", "replace")
        m = re.search(r"## Nouveautés\s+### [^\n]+\n(.*?)(?=\n###|\n## |\nEmpreinte|\Z)", t, re.S); return re.sub(r"^- ", "", m[1].strip(), flags=re.M) if m else ""
    except Exception as e: print("nouveautés :", e); return ""


def principal():
    dossier = tempfile.mkdtemp()
    if gh("release", "view", ETIQUETTE).returncode:
        gh("release", "create", ETIQUETTE, "--prerelease", "--title", "Correctifs de mise à jour",
           "--notes", "Catalogue des applis Thousand Labs et petits fichiers de mise à jour, utilisés par l'onglet « Applis » de Sunny Deck. Ce n'est pas une version de Sunny Deck.")
    avant = {}
    try:
        telecharger(f"https://github.com/{ICI}/releases/download/{ETIQUETTE}/correctifs.json", os.path.join(dossier, "avant.json"))
        avant = {a["d"]: a for a in json.load(open(os.path.join(dossier, "avant.json")))["l"]}
    except Exception as e: print("pas de catalogue précédent :", e)
    deposes = set(x["name"] for x in api(f"repos/{ICI}/releases/tags/{ETIQUETTE}").get("assets", []))
    catalogue, garder, change = [], {"correctifs.json"}, False
    for org in ORGS:
        try: depots = api(f"orgs/{org}/repos?type=public&per_page=100")
        except Exception:
            try: depots = api(f"users/{org}/repos?type=owner&per_page=100")  # compte personnel, pas une organisation
            except Exception as e: print(org, e); continue
        for dep in depots:
            d = dep["full_name"]
            if dep.get("archived"): continue
            try:
                versions = racine(d, RACINES[d]) if d in RACINES else [v for v in api(f"repos/{d}/releases?per_page={ANCIENNES + 3}") if not v["draft"] and not v["prerelease"] and apk_de(v)]
                if not versions: continue
                der = versions[0]; x = apk_de(der); dig = (x.get("digest") or "").removeprefix("sha256:")
                a = avant.get(d)
                if a and a.get("icv") == 3 and a["tag"] == der["tag_name"] and a["taille"] == x.get("size", a["taille"]) and all(c["f"] in deposes for c in a["c"].values()):
                    catalogue.append(a); garder.update(c["f"] for c in a["c"].values()); continue
                nv = os.path.join(dossier, "nouveau.apk"); telecharger(x["browser_download_url"], nv)
                s = sha(nv); x["size"] = os.path.getsize(nv)
                if d in RACINES: der["body"] = nouveautes(d, x["browser_download_url"].split("/")[5])
                if dig and dig != s: print(d, "empreinte différente, ignoré"); continue
                f = fiche(nv)
                if not f: continue
                a = {"d": d, "p": f["p"], "n": f["n"] or dep["name"].replace("-", " "), "tag": der["tag_name"], "v": f["vn"], "code": f["code"], "triple": triple(der["tag_name"], f["code"]),
                     "url": x["browser_download_url"], "taille": x["size"], "sha": s, "ic": f["ic"], "notes": (der.get("body") or "")[:400], "c": {}, "icv": 3}
                if d in RACINES: a["racine"] = True
                print(d, "icône", "oui" if f["ic"] else "non")
                for v in versions[1:ANCIENNES + 1]:
                    try:
                        va = os.path.join(dossier, "ancien.apk"); telecharger(apk_de(v)["browser_download_url"], va); sa = sha(va)
                        c = faire(va, nv)
                        if len(c) > GAIN_MINI * x["size"]: continue
                        nom = f"{f['p']}-{sa[:16]}-{s[:16]}.sdp"; chemin = os.path.join(dossier, nom); open(chemin, "wb").write(c)
                        if nom not in deposes and gh("release", "upload", ETIQUETTE, chemin, "--clobber").returncode: continue
                        a["c"][sa] = {"f": nom, "t": len(c)}; garder.add(nom)
                        print(d, v["tag_name"], "vers", der["tag_name"], len(c), "octets au lieu de", x["size"])
                    except Exception as e: print(d, v["tag_name"], e)
                catalogue.append(a); change = True
            except Exception as e: print(d, e)
    if not catalogue: print("catalogue vide, rien n'est remplacé"); return
    catalogue.sort(key=lambda a: (a["p"] == "com.thousandlabs.sunnydeck", a["n"].lower()))
    if change or set(avant) != set(a["d"] for a in catalogue):
        j = os.path.join(dossier, "correctifs.json"); json.dump({"version": 1, "l": catalogue}, open(j, "w"), ensure_ascii=False, separators=(",", ":"))
        gh("release", "upload", ETIQUETTE, j, "--clobber")
    for n in deposes - garder: gh("release", "delete-asset", ETIQUETTE, n, "--yes")
    print(len(catalogue), "applis au catalogue")


if __name__ == "__main__":
    if len(sys.argv) == 4 and sys.argv[1] == "essai":
        c = faire(sys.argv[2], sys.argv[3]); open("/tmp/essai.sdp", "wb").write(c)
        print(len(c), "octets au lieu de", os.path.getsize(sys.argv[3]))
    else:
        try: principal()
        except Exception as e: print("arrêt :", e)  # jamais d'échec : pas d'e-mail d'échec
