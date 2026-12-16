#!/data/data/com.termux/files/usr/bin/bash
#!/bin/bash
set -Eeuo pipefail

P="$(cd "$(dirname "$0")" && pwd)"
JAR="$HOME/android-sdk/android.jar"
B="$P/build"
KS="$HOME/.debug.keystore"

# ── COLORS ──────────────────────────────────
RESET='\033[0m'
BOLD='\033[1m'
RED='\033[38;5;196m'
GREEN='\033[38;5;46m'
YELLOW='\033[38;5;226m'
CYAN='\033[38;5;51m'
BLUE='\033[38;5;39m'
MAGENTA='\033[38;5;201m'
GRAY='\033[38;5;245m'

# ── TIMER ───────────────────────────────────
START=$(date +%s)
CURRENT_STEP=0
TOTAL_STEPS=5
STEP_NAME="Initializing"

format_time() {
    local s=$1
    printf '%02d:%02d:%02d' \
        $((s / 3600)) $(((s % 3600) / 60)) $((s % 60))
}

# ── LIVE DASHBOARD ──────────────────────────
draw_dashboard() {
    local now elapsed percent filled empty bar
    now=$(date +%s)
    elapsed=$((now - START))
    percent=$((CURRENT_STEP * 20))
    filled=$((percent / 5))
    empty=$((20 - filled))

    bar=""
    for ((i=0; i<filled; i++)); do
        case $((i % 4)) in
            0) bar+="${RED}█" ;;
            1) bar+="${MAGENTA}█" ;;
            2) bar+="${BLUE}█" ;;
            3) bar+="${CYAN}█" ;;
        esac
    done

    for ((i=0; i<empty; i++)); do
        bar+="${GRAY}░"
    done

    printf '\033[H'
    printf "${BOLD}${CYAN}╔══════════════════════════════════════╗${RESET}\n"
    printf "${BOLD}${CYAN}║          ULTRON BUILD SYSTEM         ║${RESET}\n"
    printf "${BOLD}${CYAN}╠══════════════════════════════════════╣${RESET}\n"
    printf "  ${GREEN}● LIVE BUILD${RESET}  ${YELLOW}⏱ %s${RESET}\n" \
        "$(format_time "$elapsed")"
    printf "  ${CYAN}Stage:${RESET} %-28s\n" "$STEP_NAME"
    printf "  ${MAGENTA}Progress:${RESET} ${bar}${RESET} ${BOLD}%3d%%${RESET}\n" "$percent"
    printf "  ${GRAY}Step: %d / %d${RESET}\n" "$CURRENT_STEP" "$TOTAL_STEPS"
    printf "${BOLD}${CYAN}╚══════════════════════════════════════╝${RESET}\n"
}

# ── BACKGROUND LIVE TIMER ───────────────────
timer_loop() {
    while true; do
        draw_dashboard
        sleep 1
    done
}

cleanup() {
    if [[ -n "${TIMER_PID:-}" ]]; then
        kill "$TIMER_PID" 2>/dev/null || true
        wait "$TIMER_PID" 2>/dev/null || true
    fi
}

finish() {
    local status=$?
    trap - EXIT
    cleanup

    if [ "$status" -eq 0 ]; then
        CURRENT_STEP=5
        STEP_NAME="BUILD COMPLETE"
        draw_dashboard
        printf "\n${GREEN}${BOLD}BUILD SUCCESSFUL ✓${RESET}\n"
    else
        printf "\n${RED}${BOLD}BUILD FAILED ✗${RESET}\n"
        printf "${YELLOW}Failed during: %s${RESET}\n" "$STEP_NAME"
    fi

    printf "${CYAN}Total time: %s${RESET}\n" \
        "$(format_time "$(( $(date +%s) - START ))")"
    printf "${GRAY}Finished: %s${RESET}\n" "$(date '+%H:%M:%S')"
}

trap cleanup INT TERM
trap finish EXIT

# ── VALIDATION ───────────────────────────────
if [ ! -f "$JAR" ]; then
    echo "android.jar missing. Run: bash setup.sh"
    exit 1
fi

rm -rf "$B"
mkdir -p "$B/gen" "$B/obj" "$B/apk" "$B/res"

# Start live display
printf '\033[2J\033[H'
timer_loop &
TIMER_PID=$!

# MAIN_LAYOUTS
RS="$B/resstage"
mkdir -p "$RS"
cp -r "$P/res/." "$RS/"
mkdir -p "$RS/layout"
find "$P/src" -path '*/main/*.xml' -exec cp {} "$RS/layout/" \;

# ── STEP 1/5 ─────────────────────────────────
CURRENT_STEP=0
STEP_NAME="Resources"
echo "== 1/5 resources"
aapt2 compile --dir "$RS" -o "$B/res/"
aapt2 link -I "$JAR" --manifest "$P/AndroidManifest.xml" \
    --java "$B/gen" -o "$B/apk/unaligned.apk" "$B/res"/*.flat
CURRENT_STEP=1

# ── STEP 2/5 ─────────────────────────────────
STEP_NAME="Java compilation"
echo "== 2/5 java"
javac -source 1.8 -target 1.8 -encoding UTF-8 -Xlint:-options \
    -classpath "$JAR" -d "$B/obj" \
    $(find "$B/gen" "$P/src" -name '*.java')
CURRENT_STEP=2

# ── STEP 3/5 ─────────────────────────────────
STEP_NAME="DEX generation"
echo "== 3/5 dex"
dx --dex --output="$B/classes.dex" "$B/obj"
CURRENT_STEP=3

# ── STEP 4/5 ─────────────────────────────────
STEP_NAME="APK packaging"
echo "== 4/5 package"
cp "$B/apk/unaligned.apk" "$B/apk/ultron.apk"
(cd "$B" && zip -qj "$B/apk/ultron.apk" classes.dex)

if command -v zipalign >/dev/null 2>&1; then
    zipalign -f -p 4 "$B/apk/ultron.apk" "$B/apk/aligned.apk"
    mv "$B/apk/aligned.apk" "$B/apk/ultron.apk"
fi
CURRENT_STEP=4

# ── STEP 5/5 ─────────────────────────────────
STEP_NAME="APK signing"
echo "== 5/5 sign"

if [ ! -f "$KS" ]; then
    keytool -genkeypair -keystore "$KS" -alias debug -keyalg RSA -keysize 2048 \
        -validity 10000 -storepass android -keypass android \
        -dname "CN=Ultron, OU=Dev, O=Ultron, L=NA, ST=NA, C=US"
fi

apksigner sign --ks "$KS" --ks-key-alias debug \
    --ks-pass pass:android --key-pass pass:android "$B/apk/ultron.apk"

apksigner verify "$B/apk/ultron.apk"
CURRENT_STEP=5
STEP_NAME="Complete"

echo
echo "APK: $B/apk/ultron.apk"
ls -lh "$B/apk/ultron.apk"
