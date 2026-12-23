// Vérifie sur ordinateur que chaque signal produit est bien relu par le décodeur de la bibliothèque.
#include <iostream>
#include <fstream>
#include "../../app/src/main/cpp/infra.h"
#include "IRrecv.h"
#include "IRac.h"
#include "IRutils.h"
static uint16_t brut[4000]; static IRrecv rx(4, 4000);
static bool relire(const std::vector<int32_t> &v, decode_results *r) {
  r->rawbuf = brut; brut[0] = 1; size_t n = v.size() < 3900 ? v.size() : 3900;
  for (size_t i = 1; i < n; i++) { int x = v[i] / kRawTick; brut[i] = x > 65535 ? 65535 : x; }
  r->rawlen = n; r->overflow = false; r->repeat = false; r->address = r->command = r->value = 0; r->bits = 0; r->decode_type = UNKNOWN;
  return rx.decode(r) && r->decode_type != UNKNOWN;
}
int main(int argc, char **argv) {
  decode_results r; int ko = 0;
  if (argc > 1) { std::ifstream f(argv[1]); std::string l; int n = 0, vides = 0, longs = 0; while (std::getline(f, l)) { auto v = coder(l); n++; if (v.size() < 12) { if (vides++ < 5) std::cout << "VIDE " << l.substr(0, 80) << "\n"; } long t = 0; for (size_t i = 1; i < v.size(); i++) t += v[i]; if (t > 2000000) longs++; if (v.size() % 2) { if (ko++ < 5) std::cout << "PAIR " << l.substr(0, 60) << "\n"; } } std::cout << n << " codes, " << vides << " vides, " << longs << " trop longs, " << ko << " parité\n"; return 0; }
  for (std::string s : {"Efb04,f708", "E0707,fd02", "S7,2", "S7,99", "P1c,a5", "Y1,15", "F1a,15", "V1a5b,15", "K1200210,1a", "K2002500,3d", "51,c", "X1,4c", "60,c", "61,3d", "M55,a"}) {
    auto v = coder(s); bool ok = relire(v, &r); std::cout << s << " -> " << (ok ? typeToString(r.decode_type) : "?") << " bits=" << r.bits << " adr=" << std::hex << r.address << " cmd=" << r.command << " val=" << r.value << std::dec << " n=" << v.size() - 1 << "\n"; }
  for (int p = 1; p <= kLastDecodeType; p++) if (IRac::isProtocolSupported((decode_type_t)p)) for (int m = -1; m <= 6; m++) {
    std::string c = capacites(p, m); static std::string avant; if (m > -1 && c == avant) continue; if (c.empty()) { std::cout << "SANS " << typeToString((decode_type_t)p) << m << "\n"; continue; } avant = c;
    char b[90]; snprintf(b, 90, "C%d,%d;1,1,46,0,0,-1,0,0,0,0,0,0,0,0;0,1,46,0,0,-1,0,0,0,0,0,0,0,0", p, m); auto v = coder(b); long t = 0; for (size_t i = 1; i < v.size(); i++) t += v[i];
    bool ok = relire(v, &r); stdAc::state_t e; std::string lu = "illisible"; if (ok) { lu = typeToString(r.decode_type); if (IRAcUtils::decodeToState(&r, &e)) lu += " " + std::to_string(e.power) + " mode" + std::to_string((int)e.mode) + " " + std::to_string((int)e.degrees); }
    std::cout << typeToString((decode_type_t)p) << "(" << p << ")," << m << " " << c << " " << v[0] << "Hz n=" << v.size() - 1 << " " << t / 1000 << "ms -> " << lu << "\n"; }
}
