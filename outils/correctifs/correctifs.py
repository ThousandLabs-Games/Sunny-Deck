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
    from PIL import Image, ImageDraw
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
    def image(i, z, prof=0):
        if i is None: return None
        if i in couleurs: return couleurs[i]
        c = max(fichiers.get(i, []), default=None)
        if not c: return None
        if c[1].endswith(".xml"):
            if prof > 1: return None
            r = refs(c[1]); return image(next(iter(r.values()), None), z, prof + 1)
        return Image.open(__import__("io").BytesIO(z.read(c[1]))).convert("RGBA")
    with zipfile.ZipFile(apk) as z:
        r = refs(xmls[0]); fg = image(r.get("foreground"), z); bg = image(r.get("background"), z)
        if not isinstance(fg, Image.Image): print("icône : premier plan en vecteur"); return ""
        S = max(fg.size); fond = Image.new("RGBA", (S, S), "#" + bg[-6:] if isinstance(bg, str) else (255, 255, 255, 255))
        if isinstance(bg, Image.Image): fond = bg.resize((S, S))
        fond.alpha_composite(fg.resize((S, S)))
        k = S * 18 // 108; ic = fond.crop((k, k, S - k, S - k)).resize((144, 144), Image.LANCZOS)
        masque = Image.new("L", (144, 144), 0); ImageDraw.Draw(masque).rounded_rectangle((0, 0, 143, 143), 32, fill=255); ic.putalpha(masque)
        o = __import__("io").BytesIO(); ic.save(o, "PNG"); return "data:image/png;base64," + base64.b64encode(o.getvalue()).decode()


def triple(tag, code):
    t = tag.lstrip("v").split(".")
    return len(t) == 3 and all(x.isdigit() for x in t) and int(t[0]) * 10000 + int(t[1]) * 100 + int(t[2]) == code


def apk_de(version):
    for x in version.get("assets", []):
        if x["name"].endswith(".apk"): return x
    return None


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
                versions = [v for v in api(f"repos/{d}/releases?per_page={ANCIENNES + 3}") if not v["draft"] and not v["prerelease"] and apk_de(v)]
                if not versions: continue
                der = versions[0]; x = apk_de(der); dig = (x.get("digest") or "").removeprefix("sha256:")
                a = avant.get(d)
                if a and a.get("icv") == 2 and a["tag"] == der["tag_name"] and a["taille"] == x["size"] and all(c["f"] in deposes for c in a["c"].values()):
                    catalogue.append(a); garder.update(c["f"] for c in a["c"].values()); continue
                nv = os.path.join(dossier, "nouveau.apk"); telecharger(x["browser_download_url"], nv)
                s = sha(nv)
                if dig and dig != s: print(d, "empreinte différente, ignoré"); continue
                f = fiche(nv)
                if not f: continue
                a = {"d": d, "p": f["p"], "n": f["n"] or dep["name"].replace("-", " "), "tag": der["tag_name"], "v": f["vn"], "code": f["code"], "triple": triple(der["tag_name"], f["code"]),
                     "url": x["browser_download_url"], "taille": x["size"], "sha": s, "ic": f["ic"], "notes": (der.get("body") or "")[:400], "c": {}, "icv": 2}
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
