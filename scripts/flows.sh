#!/usr/bin/env bash
# Plays a flow in the emulator the way a user would, and takes screenshots of it. The
# emulator is in English, so the app starts in English.
# flows.sh <expenses|savings|widget|backup|language> <apk> <screenshots folder>
set -euo pipefail
flow=$1
apk=$2
out=$3
app=com.petouha.xilek
mkdir -p "$out"
# The emulator may never answer: without a limit, a single command blocked the whole flow.
adb() { timeout 40 adb "$@"; }
trap 'adb exec-out screencap -p >"$out/last-screen.png" || true; adb logcat -d >"$out/logcat.txt" || true' EXIT

adb install -r "$apk"
# The emulator's launcher often crashes at startup, and its message covered the screenshots.
adb shell settings put global hide_error_dialogs 1
adb shell am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS >/dev/null
# Right after startup, the system is saturated and kills the apps that are slow to answer.
# We watch the processor for 3 s: the load average stays high for a minute too long.
for _ in $(seq 1 25); do
  idle=$(adb shell 'head -n 1 /proc/stat; sleep 3; head -n 1 /proc/stat' | awk '
    { total = 0; for (i = 2; i <= NF; i++) total += $i }
    NR == 1 { before = total; rest = $5 }
    NR == 2 && total > before { idle = 100 * ($5 - rest) / (total - before) }
    END { print int(idle) }') || idle=0
  echo "idle processor: $idle%"
  if [ "$idle" -ge 50 ]; then break; fi
done
# Frozen status bar, so that two screenshots can be compared.
adb shell settings put global sysui_demo_allowed 1
adb shell am broadcast -a com.android.systemui.demo -e command enter >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0930 >/dev/null
adb shell am broadcast -a com.android.systemui.demo -e command notifications -e visible false >/dev/null

# The emulator has no graphics card: a frame can take several seconds to come. So we wait for two
# identical screenshots, with the app in front. No "grep -q": it stops at the first match, adb is
# cut off, and a good screenshot would pass for a failure.
shot() {
  local file=$out/$1.png before="" now=""
  for _ in $(seq 1 25); do
    adb exec-out screencap -p >"$file"
    now=$(md5sum <"$file")
    if [ "$now" = "$before" ] &&
      adb shell dumpsys activity activities | grep "ResumedActivity.*$app" >/dev/null; then return 0; fi
    before=$now
    sleep 0.5
  done
  echo "unstable screen or closed app: $file" >&2
  return 1
}
# Outside the app (home screen, file picker), we cannot wait for it to be in front.
shot_outside() { sleep 2; adb exec-out screencap -p >"$out/$1.png"; }

theme() { adb shell cmd uimode night "$([ "$1" = dark ] && echo yes || echo no)" >/dev/null; sleep 1; }
open_app() {
  adb shell am force-stop "$app"
  # -W waits for the first frame, but sometimes never returns. What follows checks the screen.
  timeout 20 adb shell am start -W -n "$app/.MainActivity" >/dev/null || true
}
# Looks for texts on screen, like a user, and prints their center.
find_text() { python3 "$(dirname "$0")/screen.py" "$@"; }
see() { find_text "$1" >/dev/null; }
tap() {
  local points
  points=$(find_text "$@")
  while read -r x y; do adb shell input tap "$x" "$y" </dev/null; done <<<"$points"
  sleep 0.5
}
# The keypad does not move: reading the screen once is enough for the whole amount.
type_amount() {
  local keys=() i key
  for ((i = 0; i < ${#1}; i++)); do
    key="${1:i:1}"
    [ "$key" = . ] && key="Decimal point"
    keys+=("$key")
  done
  tap "${keys[@]}"
}
scroll_down() { adb shell input swipe 540 1700 540 700 500; sleep 1; }

# Pay of €2,000, rent of €600: €1,400 left. The starting point of every flow.
start_month() {
  theme dark
  open_app
  tap "Tap to enter your pay"
  type_amount 2000
  tap "Save amount"
  tap "To fill in" # the first habit: the rent
  type_amount 600
  tap "Save amount"
  see "You will have €1,400 left\."
  [ "$flow" = expenses ] && payday_in_light
  tap "Start .*"
  see "€1,400"
}
payday_in_light() {
  theme light
  see "You will have €1,400 left\." # the input survives when Android recreates the screen
  shot payday-light
  theme dark
}

expenses() {
  tap "Add"
  type_amount 14.50
  shot add-1-amount
  tap "Continue"
  shot add-2-category
  tap "Leisure"
  tap "Restaurants"
  shot add-3-details
  tap "Add expense"
  see "€1,385.50"
  shot month-undo
  tap "Undo"
  see "€1,400"

  tap "Add"
  type_amount 14.50
  tap "Continue"
  tap "Leisure"
  tap "New line"
  see "Name, in Leisure" # the field is already ready to type in
  adb shell input text Cinema
  adb shell input keyevent KEYCODE_ENTER # "OK": closes the keyboard if it is shown
  tap "Add expense"
  see "€1,385.50"
  sleep 2 # the month scrolls back up by itself first
  scroll_down
  see "Cinema"
  shot month-bottom

  tap "Leisure"
  tap "Envelope"
  type_amount 100
  tap "Save amount"
  see "€85.50 left of €100"
  tap "Cinema"
  shot line
  tap "Comes back every month"
  tap "Save line"
  see "Every month"
  shot category

  # An envelope on a line: a purchase lowers it, what is left of the month does not move.
  tap "Restaurants"
  tap "Line envelope"
  type_amount 70
  tap "Save amount"
  tap "Save line"
  see "€70 left of €70"
  tap "Restaurants"
  tap "Add an expense"
  type_amount 20
  tap "Continue"
  see "€50 will be left for Restaurants\."
  shot add-envelope
  tap "Add expense"
  see "€50 left of €70"
  shot category-envelopes
  tap "The month"
  see "€1,300"
  shot month

  # 2,000 − 600 − 14.50 − 20: everything left goes to savings.
  tap ".* before payday, .*"
  scroll_down
  see "\+ €1,365.50"
  shot payday-savings
}

savings() {
  tap "Savings"
  tap "Set aside"
  type_amount 200
  tap "Continue"
  tap "Set €200 aside"
  see "€200"
  tap "Withdraw"
  type_amount 500
  see "You have €200 set aside\."
  shot withdrawal-refused
  tap "Close"
  tap "Withdraw"
  type_amount 50
  tap "Continue"
  tap "Withdraw €50"
  see "€150"

  # Money from elsewhere goes to savings without touching the month, checked at the end of this flow
  tap "Set aside"
  tap "On top"
  type_amount 1000
  shot savings-on-top
  tap "Continue"
  tap "Add €1,000 to savings"
  see "€1,150"
  shot savings

  # Correct the pay, change the theme
  tap "Settings"
  tap "Pay"
  tap "Erase" "Erase" "Erase" "Erase"
  type_amount 2100
  tap "Save amount"
  tap "Light"
  shot settings-light
  tap "The month"
  see "€1,350"
  shot month-light
}

widget() {
  tap "Settings"
  scroll_down
  tap "Add the widget"
  tap "(?i)add to home screen|add automatically" # not just "Add", which is also the app's own button
  sleep 2
  adb shell input keyevent KEYCODE_HOME
  see "€1,400"
  shot_outside widget
  tap "Add" # the widget's "+" opens the add sheet
  see "Expense"
  type_amount 5000
  tap "Continue"
  tap "Unexpected"
  tap "Add expense"
  see "over your €2,000"
  shot overspent
  adb shell input keyevent KEYCODE_HOME
  see "over budget in .*" # the widget follows
  shot_outside widget-overspent
}

# A new phone gets everything back from the backup.
backup() {
  tap "Settings"
  scroll_down
  tap "Save a backup"
  tap "(?i)save"
  see "Backup saved\."
  shot backup

  # GitHub limits the questions from one address, and its machines share theirs: no answer is fine too
  scroll_down
  scroll_down
  tap "Look for an update"
  see "Version .* is the latest\.|GitHub cannot be reached.*"
  shot update

  adb shell input keyevent KEYCODE_HOME
  adb shell pm clear "$app" >/dev/null
  sleep 5 # Android is still erasing after it returns, and would kill an app reopened too early
  open_app
  see "Tap to enter your pay"
  scroll_down
  scroll_down
  tap "Load a backup"
  shot_outside backup-picker
  tap "xilek-.*json"
  see "€1,400"
  open_app # the app is killed then reopened: everything must be read back from the phone
  see "€1,400"
  shot month-restored
  tap ".* before payday, .*"
  shot next-payday
}

# The choice at the top of the first screen, then the one in the settings.
language() {
  theme dark
  open_app
  see "Rent"
  shot language-english
  tap "Français"
  tap "Touche pour entrer ta paie"
  type_amount 2000
  tap "Enregistrer le montant"
  see "Loyer"
  tap "À remplir"
  type_amount 600
  tap "Enregistrer le montant"
  see "Il te restera 1 400 €\."
  shot language-french
  tap "Commencer .*"
  see "1 400 €"
  shot month-french
  tap "Réglages"
  tap "English"
  see "Settings"
  shot settings-english
  tap "The month"
  see "Bills"
  see "€1,400"
  open_app # the choice must survive the app being closed
  see "Bills"
}

if [ "$flow" != language ]; then start_month; fi
"$flow"
