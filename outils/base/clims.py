#!/usr/bin/env python3
"""Marques de climatiseurs -> modèles de codes à essayer, dans l'ordre. Numéros : decode_type_t de IRremoteESP8266.
Usage : clims.py /chemin/assets/base/clims.json"""
import json, sys
P = dict(LG=10,COOLIX=15,DAIKIN=16,KELVIN=18,MITSU=20,GREE=24,ARGO=27,TROTEC=28,TOSHIBA=32,FUJITSU=33,MIDEA=34,HAIER=38,HITACHI=40,HITACHI1=41,HAIERW=44,WHIRL=45,SAMSUNG=46,ELECTRA=48,PANA=49,LG2=51,DAIKIN2=53,VESTEL=54,TECO=55,TCL=57,MHI88=59,MHI152=60,DAIKIN216=61,SHARP=62,GOODW=63,DAIKIN160=65,NEOCL=66,DAIKIN176=67,DAIKIN128=68,AMCOR=69,DAIKIN152=70,MITSU136=71,MITSU112=72,HITACHI424=73,DAIKIN64=78,AIRWELL=79,DELONGHI=80,CARRIER=84,HITACHI344=85,CORONA=86,SANYO=89,VOLTAS=90,TRANSCOLD=92,TECHNIBEL=93,MIRAGE=94,PANA32=96,ECOCLIM=98,TRUMA=100,HAIER176=101,TEKNO=102,KELON=103,TROTEC35=104,SANYO88=105,RHOSS=108,AIRTON=109,HITACHI264=111,HITACHI296=113,HAIER160=115,BOSCH=120,DAIKIN312=122,EUROM=128)
GR = 'GREE GREE:2 GREE:3 KELVIN'; MI = 'COOLIX MIDEA'; EL = 'ELECTRA'; TC = 'TCL TCL:2 TEKNO'; HA = 'HAIERW HAIER176 HAIER160 HAIER'
FU = 'FUJITSU:1 FUJITSU:3 FUJITSU:2 FUJITSU:4 FUJITSU:5 FUJITSU:6'; PA = 'PANA:5 PANA:4 PANA:3 PANA:2 PANA:1 PANA:6 PANA32'
DA = 'DAIKIN DAIKIN2 DAIKIN312 DAIKIN216 DAIKIN152 DAIKIN160 DAIKIN176 DAIKIN128 DAIKIN64'
HI = 'HITACHI424 HITACHI344 HITACHI296 HITACHI264 HITACHI HITACHI1:1 HITACHI1:2'; ME = 'MITSU MITSU136 MITSU112'; MH = 'MHI152 MHI88'
LGS = 'LG2:2 LG LG2:3 LG2:4 LG2:5 LG2:6'; SH = 'SHARP:1 SHARP:2 SHARP:3'; WH = 'WHIRL:1 WHIRL:2'; MR = 'MIRAGE:1 MIRAGE:2'; TO = 'TOSHIBA:0 TOSHIBA:1'
M = {
 'Carrier': f'{MI} CARRIER {TO} {EL} {GR}', 'Haier': HA, 'Samsung': 'SAMSUNG', 'LG': LGS, 'Gree': GR, 'Midea': MI, 'Daikin': DA, 'Hitachi': HI, 'Panasonic': PA,
 'Mitsubishi Electric': ME, 'Mitsubishi Heavy': MH, 'Fujitsu': FU, 'O General': FU, 'Toshiba': TO, 'Sharp': f'{SH} KELVIN', 'Hisense': f'KELON {TC} {GR}', 'Kelon': 'KELON', 'TCL': TC,
 'AUX': EL, 'Electra': EL, 'Electrolux': f'{EL} {TC} {MI}', 'AEG': f'{EL} {MI}', 'Frigidaire': f'{EL} {MI}', 'Centek': EL, 'Subtropic': EL, 'Airwell': f'AIRWELL {EL} {GR} {MI}', 'Amcor': 'AMCOR', 'Airton': f'AIRTON {MI} {GR}',
 'Argo': f'ARGO:1 ARGO:2 {MI}', 'Beko': f'{MI} {TC}', 'Bosch': f'BOSCH {MI}', 'Durastar': 'BOSCH', 'Comfee': MI, 'Danby': MI, 'Kaysun': MI, 'Keystone': MI, 'Lennox': MI, 'MrCool': MI, 'Pioneer': f'{MI} {TC}', 'Trotec': f'TROTEC TROTEC35 {MI}', 'Duux': 'TROTEC',
 'Corona': 'CORONA', 'Daewoo': f'{TC} {MI}', 'Leberg': TC, 'Teknopoint': 'TEKNO TCL', 'De’Longhi': f'DELONGHI {MI}', 'EcoClim': 'ECOCLIM', 'Eurom': f'EUROM {MI}', 'Goodweather': 'GOODW', 'Amana': GR, 'Cooper & Hunter': GR, 'EKOKAI': GR, 'Green': GR, 'Soleus Air': f'{GR} NEOCL', 'Ultimate': GR, 'Vaillant': GR, 'Tosot': GR, 'RusClimate': GR,
 'Daichi': HA, 'Mabe': HA, 'Kelvinator': f'KELVIN {GR} {MI}', 'GE': LGS + ' ' + HA, 'Maxell': MR, 'Mirage': MR, 'Tronitechnik': MR, 'Neoclima': 'NEOCL', 'Rhoss': 'RHOSS', 'Sanyo': 'SANYO SANYO88', 'Technibel': 'TECHNIBEL', 'Alaska': 'TECO', 'Teco': 'TECO', 'Transcold': 'TRANSCOLD', 'Truma': 'TRUMA', 'Vestel': f'VESTEL {MI}', 'Voltas': 'VOLTAS:1 VOLTAS', 'Whirlpool': f'{WH} {MI} {TC}', 'Surrey': f'{MI} CARRIER',
 'Trane': f'{GR} {MI} {TC}', 'York': f'{MI} {GR}', 'Ariston': f'{MI} {GR}', 'Inventor': f'{MI} {GR}', 'Westpoint': f'{MI} {GR} {EL} {TC} KELON', 'Nasco': f'{MI} {GR} {EL} {TC} KELON', 'Thomson': f'{TC} {MI} {GR} {EL}', 'Astech': f'{MI} {GR} {EL} {TC} KELON', 'Solstar': f'{MI} {GR} {EL} {TC} KELON', 'Continental Edison': f'{MI} {TC} {EL} {GR}', 'Brandt': f'{MI} {GR} {TC}', 'Xiaomi': f'{MI} {GR} {EL}', 'Chigo': f'{MI} {EL}',
}
TOUS = f'{MI} {GR} {EL} {TC} {HA} KELON SAMSUNG {LGS} CARRIER {TO} {SH} {PA} {ME} {MH} {DA} {HI} FUJITSU:1 FUJITSU:3 {WH} VESTEL NEOCL {MR} AIRTON ARGO:1 ARGO:2 TECO BOSCH VOLTAS:1 SANYO SANYO88 DELONGHI EUROM RHOSS AIRWELL AMCOR GOODW TECHNIBEL TRANSCOLD TROTEC35 TROTEC CORONA TRUMA ECOCLIM'
def l(s): return [[P[x.split(':')[0]], int(x.split(':')[1]) if ':' in x else -1] for x in s.split()]
json.dump({'marques': {k: l(v) for k, v in M.items()}, 'tous': l(TOUS)}, open(sys.argv[1], 'w'), ensure_ascii=False, separators=(',', ':'))
print(len(M), 'marques,', len(l(TOUS)), 'modèles de codes')
