#!/bin/bash
# Monta o APK direto com as ferramentas do Android SDK, sem dependências.
set -euo pipefail
BT=$(ls -d "$ANDROID_HOME"/build-tools/3[0-9].* | sort -V | tail -1)
JAR=$(ls -d "$ANDROID_HOME"/platforms/android-3[0-9]*/android.jar | sort -V | tail -1)
rm -rf out && mkdir -p out/gen out/cls
"$BT/aapt2" compile --dir res -o out/res.zip
"$BT/aapt2" link -o out/base.apk -I "$JAR" --manifest AndroidManifest.xml --java out/gen -A assets \
  --min-sdk-version 24 --target-sdk-version 30 --version-code "${GITHUB_RUN_NUMBER:-1}" --version-name "1.${GITHUB_RUN_NUMBER:-0}" out/res.zip
javac -nowarn -source 8 -target 8 -cp "$JAR" -d out/cls $(find src out/gen -name '*.java')
"$BT/d8" --release --lib "$JAR" --min-api 24 --output out $(find out/cls -name '*.class')
(cd out && zip -q base.apk classes.dex)
"$BT/zipalign" -f 4 out/base.apk out/aligned.apk
[ -f key.jks ] || keytool -genkeypair -keystore key.jks -storepass controle -keypass controle -alias k -keyalg RSA -validity 10000 -dname CN=controle
"$BT/apksigner" sign --ks key.jks --ks-pass pass:controle --out out/controle.apk out/aligned.apk
"$BT/apksigner" verify out/controle.apk && ls -l out/controle.apk
