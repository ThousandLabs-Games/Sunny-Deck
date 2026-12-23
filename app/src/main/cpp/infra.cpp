// Transforme un code texte en durées infrarouges.
//  E<adr>,<cmd> NEC étendu   S Samsung   5 RC5   X RC5X   6 RC6   Y/F/V Sony 12/15/20   K Kaseikyo   A RCA   P Pioneer   M NEC42
//  R<freq/100>,<durées séparées par .>,<suite d'indices>   signal brut
//  C<protocole>,<modèle>;<état>;<état précédent ou vide>     climatiseur
//     état = marche,mode,degrés*2,vitesse,voletsV,voletsH,silence,turbo,éco,lumière,filtre,nettoyage,bip,sommeil
#include "infra.h"
#include <stdio.h>
#include <stdlib.h>
#include <set>
#include "IRac.h"
#include "IRsend_test.h"
Capture capture_tl;
typedef std::vector<int32_t> V;
static void bit(V &d, int m, int e) { d.push_back(m); d.push_back(e); }
static void lsb(V &d, uint64_t v, int n, int m, int s0, int s1) { for (int i = 0; i < n; i++) bit(d, m, (v >> i) & 1 ? s1 : s0); }
// Suite de demi-bits Manchester -> durées
static void demi(V &d, const std::vector<int> &h, int t) {
  size_t i = 0; while (i < h.size() && !h[i]) i++;
  for (; i < h.size();) { size_t j = i; while (j < h.size() && h[j] == h[i]) j++; d.push_back((int)(j - i) * t); i = j; }
}
static void combler(V &d, size_t depart, int periode) {  // complète par un silence jusqu'à la période
  int s = 0; for (size_t i = depart; i < d.size(); i++) s += d[i];
  int g = periode > s + 5000 ? periode - s : 20000;
  if ((d.size() - depart) % 2) d.push_back(g); else d.back() += g;
}
static V simple(char p, uint32_t a, uint32_t c) {
  V d; int f = 38000;
  switch (p) {
    case 'E': bit(d, 9000, 4500); lsb(d, (uint64_t)(a & 0xFFFF) | (uint64_t)(c & 0xFFFF) << 16, 32, 560, 560, 1690); d.push_back(560); combler(d, 0, 108000); bit(d, 9000, 2250); d.push_back(560); break;
    case 'M': { uint64_t v = (a & 0x1FFF) | (uint64_t)(~a & 0x1FFF) << 13 | (uint64_t)(c & 0xFF) << 26 | (uint64_t)(~c & 0xFF) << 34; bit(d, 9000, 4500); lsb(d, v, 42, 560, 560, 1690); d.push_back(560); break; }
    case 'S': { a &= 255; c &= 255; for (int k = 0; k < 2; k++) { size_t n = d.size(); bit(d, 4500, 4500); lsb(d, a | a << 8 | c << 16 | (uint64_t)(~c & 255) << 24, 32, 560, 560, 1690); d.push_back(560); if (!k) combler(d, n, 108000); } break; }
    case 'P': { f = 40000; a &= 255; c &= 255; for (int k = 0; k < 2; k++) { size_t n = d.size(); bit(d, 8500, 4225); lsb(d, a | (~a & 255) << 8 | c << 16 | (uint64_t)(~c & 255) << 24, 32, 500, 500, 1500); d.push_back(500); if (!k) combler(d, n, 85000); } break; }
    case 'A': { a &= 15; c &= 255; for (int k = 0; k < 2; k++) { size_t n = d.size(); bit(d, 4000, 4000); lsb(d, a | c << 4 | (uint64_t)(~a & 15) << 12 | (uint64_t)(~c & 255) << 16, 24, 500, 1000, 2000); d.push_back(500); if (!k) combler(d, n, 64000); } break; }
    case 'Y': case 'F': case 'V': {
      f = 40000; int na = p == 'Y' ? 5 : p == 'F' ? 8 : 13;
      for (int k = 0; k < 3; k++) { size_t n = d.size(); bit(d, 2400, 600); uint32_t v = (c & 0x7F) | a << 7; for (int i = 0; i < 7 + na; i++) bit(d, (v >> i) & 1 ? 1200 : 600, 600); d.pop_back(); if (k < 2) combler(d, n, 45000); }
      break; }
    case 'K': {
      uint8_t b[6]; uint32_t id = (a >> 24) & 3, vendeur = (a >> 8) & 0xFFFF, g1 = (a >> 4) & 15, g2 = a & 15;
      b[0] = vendeur; b[1] = vendeur >> 8; uint8_t q = b[0] ^ b[1]; q = (q & 15) ^ (q >> 4);
      b[2] = q | g1 << 4; b[3] = g2 | (c & 15) << 4; b[4] = id << 6 | (c >> 4 & 0x3F); b[5] = b[2] ^ b[3] ^ b[4];
      for (int k = 0; k < 2; k++) { bit(d, 3456, 1728); for (int i = 0; i < 6; i++) lsb(d, b[i], 8, 432, 432, 1296); d.push_back(432); if (!k) d.push_back(74000); }
      break; }
    case '5': case 'X': {
      f = 36000; static int bascule = 0; bascule ^= 1;
      int second = p == 'X' ? !((c >> 6) & 1) : 1; uint32_t v = 1 << 13 | second << 12 | bascule << 11 | (a & 31) << 6 | (c & 63);
      for (int k = 0; k < 2; k++) { size_t n = d.size(); std::vector<int> h; for (int i = 13; i >= 0; i--) { int u = (v >> i) & 1; h.push_back(!u); h.push_back(u); } V t; demi(t, h, 889); if (t.size() % 2 == 0) t.pop_back(); d.insert(d.end(), t.begin(), t.end()); if (!k) combler(d, n, 113778); }
      break; }
    case '6': {
      f = 36000; static int bascule = 0; bascule ^= 1;
      for (int k = 0; k < 2; k++) {
        size_t n = d.size(); std::vector<int> h; for (int i = 0; i < 6; i++) h.push_back(1); h.push_back(0); h.push_back(0);
        #define U(x, r) for (int i_ = 0; i_ < r; i_++) h.push_back((x) ? 1 : 0); for (int i_ = 0; i_ < r; i_++) h.push_back((x) ? 0 : 1);
        U(1, 1) U(0, 1) U(0, 1) U(0, 1) U(bascule, 2)
        for (int i = 7; i >= 0; i--) { U((a >> i) & 1, 1) } for (int i = 7; i >= 0; i--) { U((c >> i) & 1, 1) }
        V t; demi(t, h, 444); if (t.size() % 2 == 0) t.pop_back(); d.insert(d.end(), t.begin(), t.end()); if (!k) combler(d, n, 107000);
      }
      break; }
    default: return V();
  }
  if (d.size() % 2 == 0) d.pop_back();
  d.insert(d.begin(), f); return d;
}
static V brut(const std::string &s) {
  size_t v1 = s.find(','), v2 = s.find(',', v1 + 1); if (v1 == std::string::npos || v2 == std::string::npos) return V();
  V t, d; d.push_back(atoi(s.c_str()) * 100); const char *p = s.c_str() + v1 + 1, *fin = s.c_str() + v2;
  while (p < fin) { char *q; long x = strtol(p, &q, 10); if (q == p) return V(); t.push_back((int32_t)x); p = q + 1; }
  for (size_t i = v2 + 1; i < s.size(); i++) { int k = s[i] <= '9' ? s[i] - '0' : s[i] - 'a' + 10; if (k < 0 || k >= (int)t.size()) return V(); d.push_back(t[k]); }
  return d;
}
static bool etat(const char *s, int proto, int modele, stdAc::state_t *e) {
  int x[14]; if (sscanf(s, "%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d", x, x+1, x+2, x+3, x+4, x+5, x+6, x+7, x+8, x+9, x+10, x+11, x+12, x+13) != 14) return false;
  e->protocol = (decode_type_t)proto; e->model = modele; e->power = x[0]; e->mode = (stdAc::opmode_t)x[1]; e->degrees = x[2] / 2.0f; e->celsius = true;
  e->fanspeed = (stdAc::fanspeed_t)x[3]; e->swingv = (stdAc::swingv_t)x[4]; e->swingh = (stdAc::swingh_t)x[5];
  e->quiet = x[6]; e->turbo = x[7]; e->econo = x[8]; e->light = x[9]; e->filter = x[10]; e->clean = x[11]; e->beep = x[12]; e->sleep = x[13] ? 0 : -1; e->clock = -1; return true;
}
static V clim(const stdAc::state_t &e, const stdAc::state_t *avant) {
  capture_tl.vider(); IRac ac(0); V r; if (!ac.sendAc(e, avant) || capture_tl.d.empty()) return r;
  r = capture_tl.d; if (r.size() % 2 == 0) r.pop_back(); r.insert(r.begin(), capture_tl.freq < 1000 ? capture_tl.freq * 1000 : capture_tl.freq); return r;
}
V coder(const std::string &s) {
  if (s.size() < 3) return V();
  if (s[0] == 'R') return brut(s.substr(1));
  if (s[0] == 'C') {
    int p, m; if (sscanf(s.c_str() + 1, "%d,%d", &p, &m) != 2 || !IRac::isProtocolSupported((decode_type_t)p)) return V();
    size_t a = s.find(';'); if (a == std::string::npos) return V(); size_t b = s.find(';', a + 1);
    stdAc::state_t e, av; if (!etat(s.c_str() + a + 1, p, m, &e)) return V();
    bool prec = b != std::string::npos && etat(s.c_str() + b + 1, p, m, &av); return clim(e, prec ? &av : NULL);
  }
  unsigned a, c; if (sscanf(s.c_str() + 1, "%x,%x", &a, &c) != 2) return V(); return simple(s[0], a, c);
}
std::string capacites(int proto, int modele) {
  if (!IRac::isProtocolSupported((decode_type_t)proto)) return "";
  stdAc::state_t b; b.protocol = (decode_type_t)proto; b.model = modele; b.power = true; b.mode = stdAc::opmode_t::kCool; b.degrees = 24; b.fanspeed = stdAc::fanspeed_t::kMedium;
  V ref = clim(b, &b); if (ref.empty()) return ""; std::string r; char t[40];
  int mn = 24, mx = 24; V x = ref; std::set<V> vus; vus.insert(ref);
  for (int g = 23; g >= 10; g--) { stdAc::state_t e = b; e.degrees = g; V y = clim(e, &b); if (!vus.insert(y).second) break; mn = g; }
  for (int g = 25; g <= 35; g++) { stdAc::state_t e = b; e.degrees = g; V y = clim(e, &b); if (!vus.insert(y).second) break; mx = g; }
  snprintf(t, sizeof t, "%d,%d|", mn, mx); r += t;
  vus.clear(); for (int m : {1, 3, 4, 2, 0}) { stdAc::state_t e = b; e.mode = (stdAc::opmode_t)m; if (vus.insert(clim(e, &b)).second) r += (char)('0' + m); } r += '|';
  vus.clear(); for (int m : {0, 1, 2, 3, 6, 4, 5}) { stdAc::state_t e = b; e.fanspeed = (stdAc::fanspeed_t)m; if (vus.insert(clim(e, &b)).second) r += (char)('0' + m); } r += '|';
  vus.clear(); vus.insert(ref); for (int m = 0; m <= 5; m++) { stdAc::state_t e = b; e.swingv = (stdAc::swingv_t)m; if (vus.insert(clim(e, &b)).second) r += (char)('0' + m); } r += '|';
  vus.clear(); vus.insert(ref); for (int m = 0; m <= 6; m++) { stdAc::state_t e = b; e.swingh = (stdAc::swingh_t)m; if (vus.insert(clim(e, &b)).second) r += (char)('0' + m); } r += '|';
  #define O(champ, val, l) { stdAc::state_t e = b; e.champ = val; if (clim(e, &b) != ref) r += l; }
  O(quiet, true, 'q') O(turbo, true, 't') O(econo, true, 'e') O(light, true, 'l') O(filter, true, 'f') O(clean, true, 'n') O(beep, true, 'b') O(sleep, 0, 's')
  return r;
}
