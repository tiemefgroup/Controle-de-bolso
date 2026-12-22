#!/bin/bash
# Prova de ponta a ponta: WebSocket -> app -> comando hid -> controle virtual -> eventos do Android
set -ux
adb install out/controle.apk
adb shell 'id; ls -lZ /dev/uhid'
python3 test/bridge.py > /tmp/bridge.txt 2>&1 &
BR=$!
adb reverse tcp:5555 tcp:15555
adb shell am start -n br.controle.bolso/.MainActivity
sleep 12
adb logcat -d -s Controle hid HidCommandDevice | tail -40
adb exec-out screencap -p > out/tela.png
echo TELA_INI; base64 -w 180 out/tela.png; echo TELA_FIM
adb shell dumpsys input | grep -A14 'Controle de bolso' | head -70
adb forward tcp:8080 tcp:8080
timeout 12 adb shell getevent -lq > /tmp/ev.txt &
EV=$!
sleep 2
python3 test/ws.py
wait $EV
kill $BR
cat /tmp/bridge.txt /tmp/ev.txt
for k in 'BTN_GAMEPAD\|BTN_SOUTH\|BTN_A' ABS_X ABS_GAS ABS_HAT0Y; do grep -q "$k" /tmp/ev.txt || { echo "FALTOU $k"; exit 1; }; done
