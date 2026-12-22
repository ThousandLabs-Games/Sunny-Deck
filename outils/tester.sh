#!/bin/sh
# Dessine la scène et les widgets sur ordinateur (images dans /tmp/v)
set -e; cd "$(dirname "$0")/.."; python3 outils/test/shim.py; rm -rf /tmp/vc; mkdir -p /tmp/vc
javac -nowarn -d /tmp/vc $(find outils/test/shim outils/test/pkg -name '*.java') app/src/main/java/com/thousandlabs/vigie/Decor.java app/src/main/java/com/thousandlabs/vigie/Cartes.java 2>&1 | grep -v JAVA_TOOL || true
java -Djava.awt.headless=true -cp /tmp/vc ${1:-com.thousandlabs.vigie.Rendu} 2>&1 | grep -v JAVA_TOOL
