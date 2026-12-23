// Thousand Labs : remplace l'émetteur de test de la bibliothèque.
// Au lieu d'allumer une diode, on note chaque durée (microsecondes) dans une liste que le téléphone émet ensuite.
#ifndef CAPTURE_TL
#define CAPTURE_TL
#include <stdint.h>
#include <vector>
#include "IRrecv.h"
#include "IRsend.h"
#include "IRtimer.h"
struct Capture { std::vector<int32_t> d; uint32_t freq = 38000; void vider() { d.clear(); freq = 38000; } };
extern Capture capture_tl;
class IRsendTest : public IRsend {
 public:
  explicit IRsendTest(uint16_t x, bool i = false, bool j = true) : IRsend(x, i, j) {}
  // Exigé par IRac.cpp, jamais utilisé ici.
  decode_results capture;
  void makeDecodeResult(uint16_t = 0) {}
  void reset() {}
  uint16_t mark(uint16_t us) { note(us, false); return 0; }
  void space(uint32_t us) { note(us, true); }
 private:
  void note(uint32_t us, bool vide) {
    if (!us) return;
    std::vector<int32_t> &d = capture_tl.d;
    capture_tl.freq = _freq_unittest;
    if (d.empty() && vide) return;
    if ((d.size() % 2 == 0) == vide) d.back() += us; else d.push_back(us);
  }
};
#endif
