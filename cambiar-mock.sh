#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 1 || ! -f "$1" ]]; then
    printf 'Uso: bash cambiar-mock.sh escenarios/normal.json\n' >&2
    exit 1
fi

if [[ -n "${ROBOT_ADB:-}" ]]; then
    adb_bin="$ROBOT_ADB"
elif command -v adb >/dev/null 2>&1; then
    adb_bin="$(command -v adb)"
elif [[ -x "$HOME/Library/Android/sdk/platform-tools/adb" ]]; then
    adb_bin="$HOME/Library/Android/sdk/platform-tools/adb"
elif [[ -n "${ANDROID_HOME:-}" && -x "$ANDROID_HOME/platform-tools/adb" ]]; then
    adb_bin="$ANDROID_HOME/platform-tools/adb"
else
    printf 'No se encontró adb. Configurar ROBOT_ADB con la ruta a platform-tools/adb.\n' >&2
    exit 1
fi

# Escribe únicamente la configuración de laboratorio, sin tocar Room.
# Se usa un archivo temporal para evitar leer JSON incompleto durante una consulta.
"$adb_bin" shell -T "run-as ar.edu.dai.robotmonitor sh -c 'mkdir -p files && cat > files/mock_config.json.tmp && mv files/mock_config.json.tmp files/mock_config.json'" < "$1"
printf 'Configuración instalada: %s. Pulsar Actualizar o Consultar operador.\n' "$1"
