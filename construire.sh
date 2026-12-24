#!/usr/bin/env bash
# Construit build/meteo-montreal.apk. Outils : JDK 11+, aapt2, zipalign, apksigner, dx (paquets Debian/Ubuntu : aapt zipalign apksigner dalvik-exchange).
# ANDROID_JAR : chemin d'un android.jar de l'API 34.
set -euo pipefail; cd "$(dirname "$0")"
JAR="${ANDROID_JAR:?indique ANDROID_JAR}"; rm -rf build; mkdir -p build/{gen,classes,dex}
aapt2 compile --dir res -o build/res.zip
aapt2 link -o build/base.apk -I "$JAR" --manifest AndroidManifest.xml --java build/gen build/res.zip
javac -encoding UTF-8 -nowarn --release 8 -cp "$JAR" -d build/classes $(find src build/gen -name '*.java') 2>&1 | grep -v -E "Picked up|warning|^1 " || true
dalvik-exchange --dex --min-sdk-version=26 --output=build/dex/classes.dex build/classes
(cd build/dex && zip -q ../base.apk classes.dex)
zipalign -f 4 build/base.apk build/aligne.apk
[ -f cle/cle.pass ] || { mkdir -p cle; (umask 077; openssl rand -hex 16 > cle/cle.pass); }
[ -f cle/cle.jks ] || keytool -genkeypair -keystore cle/cle.jks -storepass:file cle/cle.pass -alias meteo -keyalg RSA -keysize 2048 -validity 20000 -dname "CN=Meteo Montreal" 2>/dev/null
apksigner sign --ks cle/cle.jks --ks-pass file:cle/cle.pass --out build/meteo-montreal.apk build/aligne.apk
ls -l build/meteo-montreal.apk
