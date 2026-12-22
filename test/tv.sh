#!/bin/bash
# Prova de ponta a ponta: WebSocket -> app -> controle virtual -> eventos do Android
set -ux
adb install out/controle.apk
# O emulador vem com a depuração pela rede fechada; aqui ela é aberta como numa TV que já a aceita.
adb tcpip 5555
sleep 5
adb reconnect offline
timeout 40 adb wait-for-device
adb devices
adb shell 'getprop service.adb.tcp.port; netstat -ltn | grep 5555; ls -lZ /dev/uhid; id'
adb shell am start -n br.controle.bolso/.MainActivity
sleep 12
adb logcat -d -s Controle hid HidCommandDevice | tail -40
adb shell dumpsys input | grep -A12 'Controle de bolso' | head -40
adb forward tcp:8080 tcp:8080
timeout 12 adb shell getevent -lq > /tmp/ev.txt &
sleep 2
python3 test/ws.py
wait
cat /tmp/ev.txt
grep -q 'BTN_GAMEPAD\|BTN_SOUTH\|BTN_A' /tmp/ev.txt && grep -q ABS_X /tmp/ev.txt && grep -q ABS_GAS /tmp/ev.txt && grep -q ABS_HAT0Y /tmp/ev.txt
