#!/usr/bin/env bash
# Vérification automatique de l'APK Écran+ sur un émulateur Android :
# installation, premier lancement (demande d'accès à l'usage), écran principal,
# temps d'écran réel qui augmente, service en arrière-plan, réglage de l'objectif.
set -u

APK="${1:-dist/EcranPlus.apk}"
PKG="fr.ecranplus.app"
ACT="$PKG/.MainActivity"
OUT="verification"
WAIT_LIVE="${WAIT_LIVE:-75}"

mkdir -p "$OUT"

fail() {
  echo "ECHEC: $*" >&2
  adb exec-out screencap -p > "$OUT/echec.png" 2>/dev/null || true
  adb shell uiautomator dump /sdcard/ui-echec.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/ui-echec.xml > "$OUT/ui-echec.xml" 2>/dev/null || true
  exit 1
}

dump_ui() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1 || true
  adb exec-out cat /sdcard/window_dump.xml 2>/dev/null || true
}

ui_texts() {
  python3 - "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(0)
for node in root.iter('node'):
    for key in ('text', 'content-desc'):
        value = (node.attrib.get(key) or '').strip()
        if value:
            print(value)
PY
}

ui_value() {
  python3 - "$1" "$2" <<'PY'
import sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
rid = sys.argv[2]
for node in root.iter('node'):
    if node.attrib.get('resource-id', '').endswith('/' + rid):
        value = (node.attrib.get('text') or '').strip()
        if not value:
            value = (node.attrib.get('content-desc') or '').strip()
        if value:
            print(value)
            sys.exit(0)
sys.exit(1)
PY
}

find_center() {
  python3 - "$1" "$2" <<'PY'
import re, sys, xml.etree.ElementTree as ET
try:
    root = ET.parse(sys.argv[1]).getroot()
except Exception:
    sys.exit(1)
pattern = re.compile(sys.argv[2], re.I)
candidates = []
for node in root.iter('node'):
    label = ' '.join(x for x in [(node.attrib.get('text') or '').strip(),
                                 (node.attrib.get('content-desc') or '').strip()] if x)
    if not label or not pattern.search(label):
        continue
    match = re.match(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.attrib.get('bounds', ''))
    if not match:
        continue
    x1, y1, x2, y2 = map(int, match.groups())
    if x2 <= x1 or y2 <= y1:
        continue
    clickable = node.attrib.get('clickable', '') == 'true'
    candidates.append((clickable, (x2 - x1) * (y2 - y1), x1, y1, x2, y2, label))
if not candidates:
    sys.exit(1)
candidates.sort(reverse=True)
_, _, x1, y1, x2, y2, _ = candidates[0]
print((x1 + x2) // 2, (y1 + y2) // 2)
PY
}

tap_node() {
  local coords
  coords="$(find_center "$1" "$2")" || return 1
  set -- $coords
  adb shell input tap "$1" "$2"
}

wait_for_id() {
  local rid="$1" timeout="${2:-25}" i ui
  for i in $(seq 1 "$timeout"); do
    ui="$(dump_ui)"
    if [ -n "$ui" ] && printf '%s' "$ui" | grep -q "/$rid\""; then
      printf '%s' "$ui" > "$OUT/ui-courant.xml"
      return 0
    fi
    sleep 1
  done
  return 1
}

refresh_ui() {
  local ui
  ui="$(dump_ui)"
  [ -n "$ui" ] || fail "arbre d'interface illisible"
  printf '%s' "$ui" > "$OUT/ui-courant.xml"
}

echo "=== APK : $APK"
test -f "$APK" || fail "APK introuvable : $APK"
ls -lh "$APK"
sha256sum "$APK" | tee "$OUT/apk-sha256.txt"

echo "=== Attente de l'émulateur"
adb wait-for-device
booted=0
for i in $(seq 1 90); do
  if [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
    booted=1
    break
  fi
  sleep 2
done
[ "$booted" = "1" ] || fail "l'émulateur n'a pas fini de démarrer"
adb shell getprop ro.build.version.release | sed 's/^/Android /'

echo "=== Réglages de stabilité de l'émulateur"
adb shell input keyevent KEYCODE_WAKEUP >/dev/null 2>&1 || true
adb shell wm dismiss-keyguard >/dev/null 2>&1 || true
adb shell settings put global hide_error_dialogs 1 || true
adb shell settings put global window_animation_scale 0 || true
adb shell settings put global transition_animation_scale 0 || true
adb shell settings put global animator_duration_scale 0 || true

echo "=== Installation de l'APK"
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -r "$APK" > "$OUT/installation.txt" 2>&1 || fail "installation impossible : $(cat "$OUT/installation.txt")"
adb shell pm list packages | grep -q "package:$PKG" || fail "paquet $PKG absent après installation"
# On vide logcat après l'installation : le remplacement du paquet peut provoquer
# une erreur de démarrage interne au framework Android, sans rapport avec l'appli.
adb logcat -c || true
echo "OK: APK installé"

echo "=== Premier lancement : demande de l'accès à l'usage"
adb shell am start -W -n "$ACT" > "$OUT/lancement-initial.txt" 2>&1 || fail "lancement impossible"
opened=0
for i in $(seq 1 20); do
  focus="$(adb shell dumpsys activity activities 2>/dev/null | grep -E 'mResumedActivity|topResumedActivity' | head -1)"
  if printf '%s' "$focus" | grep -q "com.android.settings"; then
    opened=1
    break
  fi
  sleep 1
done
adb exec-out screencap -p > "$OUT/01-demande-permission.png" || true
[ "$opened" = "1" ] || fail "l'écran d'autorisation d'accès à l'usage ne s'est pas ouvert au premier lancement"
echo "OK: demande d'autorisation d'accès à l'usage ouverte au premier lancement"
adb shell input keyevent KEYCODE_BACK
sleep 2

echo "=== Attribution de l'autorisation d'usage (équivalent du réglage manuel)"
adb shell appops set "$PKG" GET_USAGE_STATS allow || fail "impossible d'accorder GET_USAGE_STATS"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true
adb shell am force-stop "$PKG"
sleep 1

echo "=== Lancement de l'écran principal"
adb shell am start -W -n "$ACT" > "$OUT/lancement.txt" 2>&1 || fail "lancement impossible"
wait_for_id "tvScreenTime" 25 || fail "écran principal non affiché"
refresh_ui
cp "$OUT/ui-courant.xml" "$OUT/ui-accueil.xml"
ui_texts "$OUT/ui-accueil.xml" > "$OUT/textes-accueil.txt"

for rid in statusPill tvScreenTime tvGoal tvGoalPct tvGoalDetail tvPointsToday tvTotalPoints tvLevelName; do
  ui_value "$OUT/ui-accueil.xml" "$rid" >/dev/null || fail "élément $rid absent de l'écran principal"
done
for label in "ÉCRAN+" "TEMPS D'ÉCRAN AUJOURD'HUI" "OBJECTIF QUOTIDIEN" "POINTS DU JOUR" "TOTAL"; do
  grep -Fq "$label" "$OUT/textes-accueil.txt" || fail "texte manquant sur l'écran principal : $label"
done
status="$(ui_value "$OUT/ui-accueil.xml" statusPill)"
goal="$(ui_value "$OUT/ui-accueil.xml" tvGoal)"
echo "Statut : $status | Objectif : $goal"
printf '%s' "$status" | grep -q "SUIVI EN DIRECT" || fail "statut inattendu : $status"
[ "$goal" = "3 h 00" ] || fail "objectif par défaut incorrect : $goal"
echo "OK: écran principal complet (objectif 3 h 00 par défaut)"
adb exec-out screencap -p > "$OUT/02-accueil.png" || true

echo "=== Service de suivi en arrière-plan"
adb shell dumpsys activity services "$PKG" > "$OUT/services.txt" 2>&1 || true
grep -q "MonitorService" "$OUT/services.txt" || fail "le service MonitorService ne tourne pas"
echo "OK: MonitorService en premier plan"
adb shell dumpsys notification --noredact > "$OUT/notifications.txt" 2>&1 || true
grep -q "Écran+" "$OUT/notifications.txt" && echo "OK: notification de suivi présente" || echo "Info: notification non visible dans dumpsys"

before_time="$(ui_value "$OUT/ui-accueil.xml" tvScreenTime)"
before_points="$(ui_value "$OUT/ui-accueil.xml" tvPointsToday)"
echo "Avant : temps=$before_time points=$before_points"

echo "=== Temps d'écran réel : $WAIT_LIVE s dans une autre appli (Réglages Android), Écran+ en arrière-plan"
adb shell am start -W -a android.settings.SETTINGS >/dev/null 2>&1 || true
sleep "$WAIT_LIVE"
adb shell am start -W -n "$ACT" >/dev/null 2>&1 || true
sleep 2
wait_for_id "tvScreenTime" 15 || fail "retour sur Écran+ impossible"
refresh_ui
cp "$OUT/ui-courant.xml" "$OUT/ui-apres-live.xml"
ui_texts "$OUT/ui-apres-live.xml" > "$OUT/textes-apres-live.txt"
after_time="$(ui_value "$OUT/ui-apres-live.xml" tvScreenTime)"
after_points="$(ui_value "$OUT/ui-apres-live.xml" tvPointsToday)"
after_total="$(ui_value "$OUT/ui-apres-live.xml" tvTotalPoints)"
after_streak="$(ui_value "$OUT/ui-apres-live.xml" tvStreak)"
echo "Après : temps=$after_time points=$after_points total=$after_total série=$after_streak"
python3 - "$before_time" "$after_time" "$before_points" "$after_points" <<'PY' || fail "le temps d'écran ou les points n'ont pas augmenté en direct"
import sys
def secs(v):
    h, m, s = [int(x) for x in v.split(':')]
    return h * 3600 + m * 60 + s
b, a = secs(sys.argv[1]), secs(sys.argv[2])
bp = int(sys.argv[3].replace(' ', '').replace('\u202f', ''))
ap = int(sys.argv[4].replace(' ', '').replace('\u202f', ''))
print(f"Delta temps : {a - b} s | Delta points : {ap - bp}")
if a - b < 45:
    sys.exit(1)
if ap <= bp:
    sys.exit(2)
PY
echo "OK: temps d'écran réel lu en direct et points crédités pendant que l'appli était en arrière-plan"
adb exec-out screencap -p > "$OUT/03-accueil-apres-live.png" || true

echo "=== Réglage de l'objectif (+15 min puis retour à 3 h)"
refresh_ui
tap_node "$OUT/ui-courant.xml" '^RÉGLAGES$' || fail "bouton RÉGLAGES introuvable"
sleep 1
wait_for_id "tvDialogGoal" 10 || fail "la fenêtre de réglages ne s'est pas ouverte"
refresh_ui
cp "$OUT/ui-courant.xml" "$OUT/ui-reglages.xml"
ui_texts "$OUT/ui-reglages.xml" > "$OUT/textes-reglages.txt"
grep -Fq "OBJECTIF QUOTIDIEN" "$OUT/textes-reglages.txt" || fail "libellé OBJECTIF QUOTIDIEN absent"
grep -Fq "SUIVI EN ARRIÈRE-PLAN" "$OUT/textes-reglages.txt" || fail "option de suivi en arrière-plan absente"
adb exec-out screencap -p > "$OUT/04-reglages.png" || true
tap_node "$OUT/ui-reglages.xml" '^\+ 15$' || fail "bouton + 15 introuvable"
sleep 1
refresh_ui
cp "$OUT/ui-courant.xml" "$OUT/ui-reglages-315.xml"
dialog_goal="$(ui_value "$OUT/ui-reglages-315.xml" tvDialogGoal)"
[ "$dialog_goal" = "3 h 15" ] || fail "l'objectif n'a pas changé dans la fenêtre : $dialog_goal"
tap_node "$OUT/ui-reglages-315.xml" '^VALIDER$' || fail "bouton VALIDER introuvable"
sleep 2
refresh_ui
goal="$(ui_value "$OUT/ui-courant.xml" tvGoal)"
[ "$goal" = "3 h 15" ] || fail "objectif 3 h 15 non appliqué : $goal"
echo "OK: objectif modifié à 3 h 15"

tap_node "$OUT/ui-courant.xml" '^RÉGLAGES$' || fail "bouton RÉGLAGES introuvable (2e ouverture)"
sleep 1
wait_for_id "tvDialogGoal" 10 || fail "la fenêtre de réglages ne s'est pas rouverte"
refresh_ui
tap_node "$OUT/ui-courant.xml" '^3 H$' || fail "raccourci 3 H introuvable"
sleep 1
refresh_ui
tap_node "$OUT/ui-courant.xml" '^VALIDER$' || fail "bouton VALIDER introuvable (2e validation)"
sleep 2
refresh_ui
goal="$(ui_value "$OUT/ui-courant.xml" tvGoal)"
[ "$goal" = "3 h 00" ] || fail "retour à l'objectif 3 h 00 impossible : $goal"
echo "OK: objectif revenu à 3 h 00"

echo "=== Capture du bas de l'écran (niveau, série, historique)"
size="$(adb shell wm size 2>/dev/null | tr -d '\r' | sed -n 's/.*Physical size: \([0-9]*\)x\([0-9]*\).*/\1 \2/p')"
set -- ${size:-1080 2400}
cx=$(( $1 / 2 ))
cy1=$(( $2 * 78 / 100 ))
cy2=$(( $2 * 25 / 100 ))
adb shell input swipe "$cx" "$cy1" "$cx" "$cy2" 260
sleep 1
adb shell input swipe "$cx" "$cy1" "$cx" "$cy2" 260
sleep 2
adb exec-out screencap -p > "$OUT/05-bas-ecran.png" || true

echo "=== Vérification des niveaux, de la série et de l'historique (bas de l'écran)"
refresh_ui
cp "$OUT/ui-courant.xml" "$OUT/ui-bas.xml"
ui_texts "$OUT/ui-bas.xml" > "$OUT/textes-final.txt"
for rid in tvLevelTitle tvLevelPts tvNextLevel tvStreak tvStreakNote historyChart; do
  ui_value "$OUT/ui-bas.xml" "$rid" >/dev/null || fail "élément $rid absent du bas de l'écran"
done
for label in "SÉRIE DE JOURS RÉUSSIS" "7 DERNIERS JOURS" "NIVEAU "; do
  grep -Fq "$label" "$OUT/textes-final.txt" || fail "texte manquant en bas de l'écran : $label"
done
grep -E "^NIVEAU [0-9]+ · " "$OUT/textes-final.txt" | head -1 || fail "ligne de niveau absente"
grep -E "^[0-9]+ jours?$" "$OUT/textes-final.txt" | head -1 || fail "série absente"
chart_desc="$(python3 - "$OUT/ui-courant.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for n in root.iter('node'):
    d = (n.attrib.get('content-desc') or '')
    if d.startswith('Historique des 7 derniers jours'):
        print(d); break
PY
)"
[ -n "$chart_desc" ] || fail "description de l'historique absente"
echo "OK: historique 7 jours -> $chart_desc"

echo "=== Test de l'alerte objectif dépassé et du bonus de journée (si accès root disponible)"
adb root >/dev/null 2>&1 || true
sleep 2
if [ "$(adb shell id -u 2>/dev/null | tr -d '\r')" = "0" ]; then
  PREFS="/data/data/$PKG/shared_prefs/ecranplus_prefs.xml"
  adb shell am force-stop "$PKG"
  sleep 1
  adb exec-out cat "$PREFS" > "$OUT/prefs-avant.xml" 2>/dev/null || true
  if [ -s "$OUT/prefs-avant.xml" ]; then
    python3 - "$OUT/prefs-avant.xml" "$OUT/prefs-simulation.xml" <<'PY' || fail "préparation du scénario impossible"
import datetime, html, json, re, sys
src = open(sys.argv[1], encoding='utf-8').read()
m = re.search(r'<string name="days">(.*?)</string>', src, re.S)
if not m:
    sys.exit(1)
days = json.loads(html.unescape(m.group(1)))
today = days[-1]['d'] if days else '2026-12-16'
yesterday = (datetime.date.fromisoformat(today) - datetime.timedelta(days=1)).isoformat()
if not any(d.get('d') == yesterday for d in days):
    days.insert(0, {'d': yesterday, 's': 3600000, 'g': 180, 'p': 600, 'c': 600, 'b': 0, 'f': False, 'ok': True})
for d in days:
    if d.get('d') == today:
        d['s'] = 11400000
        d['ok'] = False
new_days = json.dumps(days, separators=(',', ':')).replace('"', '&quot;')
out = src[:m.start(1)] + new_days + src[m.end(1):]
out = re.sub(r'(<long name="total_points" value=")\d+(" />)', r'\g<1>1812\g<2>', out)
open(sys.argv[2], 'w', encoding='utf-8').write(out)
PY
    uid="$(adb shell stat -c %u "$PREFS" 2>/dev/null | tr -d '\r')"
    gid="$(adb shell stat -c %g "$PREFS" 2>/dev/null | tr -d '\r')"
    adb push "$OUT/prefs-simulation.xml" /data/local/tmp/prefs-simulation.xml >/dev/null
    adb shell "cp /data/local/tmp/prefs-simulation.xml '$PREFS' && chown ${uid:-0}:${gid:-0} '$PREFS' && chmod 660 '$PREFS' && restorecon '$PREFS'" >/dev/null 2>&1 || fail "écriture des préférences impossible"
    adb shell am start -W -n "$ACT" >/dev/null 2>&1
    sleep 8
    refresh_ui
    cp "$OUT/ui-courant.xml" "$OUT/ui-depasse.xml"
    status="$(ui_value "$OUT/ui-depasse.xml" statusPill)"
    alert="$(ui_value "$OUT/ui-depasse.xml" tvAlert)"
    pct="$(ui_value "$OUT/ui-depasse.xml" tvGoalPct)"
    total="$(ui_value "$OUT/ui-depasse.xml" tvTotalPoints)"
    echo "Statut : $status | Alerte : $alert | Objectif : $pct | Total : $total"
    printf '%s' "$status" | grep -q "OBJECTIF DÉPASSÉ" || fail "alerte objectif dépassé absente"
    printf '%s' "$alert" | grep -q "PLUS DE POINTS" || fail "bandeau d'alerte absent"
    [ "$pct" = "100 % de l'objectif" ] || fail "progression objectif dépassé incorrecte : $pct"
    [ "$total" = "1 872" ] || fail "bonus de journée non crédité (total attendu 1 872, obtenu $total)"
    adb shell dumpsys notification --noredact > "$OUT/notifications-bonus.txt" 2>&1 || true
    grep -q "Journée réussie" "$OUT/notifications-bonus.txt" || fail "notification de bonus absente"
    adb exec-out screencap -p > "$OUT/06-objectif-depasse.png" || true
    echo "OK: alerte objectif dépassé, points gelés, bonus +60 et notification de journée réussie"
  else
    echo "Info: préférences illisibles, test de dépassement ignoré"
  fi
else
  echo "Info: accès root indisponible, test de dépassement ignoré"
fi

echo "=== Contrôle des plantages"
adb shell pidof "$PKG" > "$OUT/pid.txt" 2>&1 || fail "l'application n'est plus en cours d'exécution"
adb shell logcat -d > "$OUT/logcat.txt" 2>&1 || true
if python3 - "$OUT/logcat.txt" <<'PY'
import sys
lines = open(sys.argv[1], encoding='utf-8', errors='replace').read().splitlines()
blocks, cur = [], None
for line in lines:
    if 'FATAL EXCEPTION' in line:
        if cur:
            blocks.append(cur)
        cur = [line]
    elif cur is not None:
        cur.append(line)
        if len(cur) > 45:
            blocks.append(cur)
            cur = None
if cur:
    blocks.append(cur)
bad = []
for block in blocks:
    text = '\n'.join(block)
    if 'Process: fr.ecranplus.app' in text and 'at fr.ecranplus.app.' in text:
        bad.append(text)
if bad:
    print('\n---\n'.join(bad))
    sys.exit(1)
sys.exit(0)
PY
then
  echo "OK: aucun plantage de l'application"
else
  fail "plantage de l'application détecté dans logcat"
fi

echo "=== VÉRIFICATION TERMINÉE AVEC SUCCÈS"
