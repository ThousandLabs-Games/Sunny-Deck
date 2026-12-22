#!/bin/sh
# Compile l'APK sans Gradle : paquets Debian/Ubuntu aapt, dalvik-exchange, zipalign, apksigner, libandroid-23-java
set -e; cd "$(dirname "$0")/.."; M=app/src/main; J=/usr/lib/android-sdk/platforms/android-23/android.jar; O=build/local; rm -rf $O; mkdir -p $O/gen $O/cls $O/stub $O/dex
sed 's|<manifest |<manifest package="com.thousandlabs.vigie" android:versionCode="1" android:versionName="essai" |; s|<uses-permission|<uses-sdk android:minSdkVersion="26" android:targetSdkVersion="34" /><uses-permission|' $M/AndroidManifest.xml > $O/AndroidManifest.xml
aapt package -f -m -J $O/gen -M $O/AndroidManifest.xml --rename-manifest-package com.thousandlabs.sunnydeck -S $M/res -A $M/assets -I $J -0 arsc -0 ttf -F $O/base.apk
javac -nowarn -source 8 -target 8 -bootclasspath $J -d $O/stub $(find outils/stubs -name '*.java')
javac -nowarn -source 8 -target 8 -encoding UTF-8 -bootclasspath $J -classpath $O/stub -d $O/cls $(find $M/java $O/gen -name '*.java')
dalvik-exchange --dex --min-sdk-version=26 --output=$O/dex/classes.dex $O/cls
(cd $O/dex && zip -q ../base.apk classes.dex); zipalign -f 4 $O/base.apk $O/aligne.apk
[ -f "$CLE" ] || { echo "Indiquez la clé : CLE=/chemin/cle.jks"; exit 1; }
apksigner sign --ks "$CLE" --ks-pass env:CLE_MDP --out $O/SunnyDeck.apk $O/aligne.apk; apksigner verify --verbose $O/SunnyDeck.apk | head -4; ls -la $O/SunnyDeck.apk
