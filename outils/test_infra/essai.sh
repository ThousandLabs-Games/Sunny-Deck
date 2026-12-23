#!/bin/sh
# Compile le moteur infrarouge sur ordinateur et vérifie que les signaux sont relus correctement (g++ nécessaire).
set -e; cd "$(dirname "$0")/../.."; S=app/src/main/cpp; O=build/essai; mkdir -p $O; F="-std=c++17 -O1 -w -DUNIT_TEST -D_IR_LOCALE_=en-AU -I$S/irremote"
for f in $S/irremote/*.cpp $S/infra.cpp outils/test_infra/essai.cpp; do o=$O/$(basename $f .cpp).o; [ $o -nt $f ] || g++ $F -c $f -o $o; done; g++ $O/*.o -o $O/essai; $O/essai "$@"
