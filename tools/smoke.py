"""Emulator test: opens each screen, places each widget, taps widget buttons, reboots."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.discipline.app"
LAUNCHER = "com.google.android.apps.nexuslauncher"
os.makedirs("shots", exist_ok=True)
report = []
failed = False


def adb(*args, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def sh(*args):
    return adb("shell", *args)


def shot(name):
    with open(f"shots/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def nodes():
    sh("rm", "-f", "/sdcard/ui.xml")
    sh("uiautomator", "dump", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml", binary=True))
    except ET.ParseError:
        return []
    out = []
    for n in root.iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        out.append((n.get("text") or "", n.get("package"), (x1 + x2) // 2, (y1 + y2) // 2))
    return out


def find(pattern, package=None):
    return [n for n in nodes() if re.search(pattern, n[0]) and (package is None or n[1] == package)]


def tap_node(n, wait=5):
    sh("input", "tap", str(n[2]), str(n[3]))
    time.sleep(wait)


def check(label, ok):
    global failed
    report.append(f"{'PASS' if ok else 'FAIL'} {label}")
    failed = failed or not ok


def open_route(route):
    sh("am", "start", "-n", f"{APP}/.MainActivity", "-d", f"discipline://{route}")
    time.sleep(4)


def scroll_to(pattern):
    for _ in range(25):
        found = [n for n in find(pattern, APP) if n[3] < 2100]
        if found:
            return found[0]
        sh("input", "swipe", "540", "1700", "540", "1100", "600")
        time.sleep(1)
    return None


def home():
    sh("input", "keyevent", "KEYCODE_HOME")
    time.sleep(5)


def quote_text():
    return [n[0] for n in nodes() if n[0].endswith(".") and n[1] != "com.android.systemui"]


def bound(label):
    """Notes which of our widgets Android has placed, from the system's own records."""
    text = sh("dumpsys", "appwidget")
    section = text[text.find("Widgets:"):text.find("Hosts:")]
    names = re.findall(r"com\.discipline\.app[/\w.]*?(\w+WidgetReceiver)", section)
    report.append(f"INFO placed widgets {label}: {names}")


def place(title, name):
    """Empties the home screen, then adds one widget from the in-app gallery."""
    sh("pm", "clear", LAUNCHER)
    home()
    time.sleep(8)
    open_route("home")
    open_route("widgets")
    for _ in range(25):
        now = nodes()
        heading = [n for n in now if n[0].startswith(title + " ·")]
        if heading:
            below = [n for n in now if n[0] == "Add to home screen" and heading[0][3] < n[3] < 2100]
            if below:
                tap_node(below[0], 4)
                ok = [n for n in nodes() if n[1] != APP and re.match(r"(?i)^(add|add automatically|add to home screen)$", n[0])]
                if ok:
                    tap_node(ok[-1])
                home()
                shot(f"widget_{name}")
                return
        sh("input", "swipe", "540", "1700", "540", "1100", "600")
        time.sleep(1)
    shot(f"widget_{name}")


sh("settings", "put", "global", "hide_error_dialogs", "1")
sh("cmd", "uimode", "night", "yes")
time.sleep(90)
home()
adb("install", "-r", "-g", sys.argv[1])
adb("logcat", "-c")

for route in ["home", "streak", "focus", "meditate", "habits", "urge"]:
    open_route(route)
    shot(route)
    check(f"app running on {route} screen", bool(sh("pidof", APP).strip()))

open_route("home")
open_route("streak")
button = scroll_to("^Start streak now$")
if button:
    tap_node(button, 2)
check("streak started", bool(button))

place("NOFAP STREAK", "streak")
check("streak widget on home screen", bool(find("^STREAK$")))
place("DASHBOARD", "dashboard")
check("dashboard widget on home screen", bool(find("^DISCIPLINE$")))

place("FOCUS TIMER", "focus")
start = find("^START$")
check("focus widget on home screen", bool(start))
if start:
    tap_node(start[0], 8)
    shot("widget_focus_running")
    # The screen text cannot be read while the countdown ticks, so PAUSE is tapped by position.
    sh("input", "tap", "174", "633")
    time.sleep(8)
    shot("widget_focus_paused")
    resume = find("^RESUME$")
    check("START then PAUSE work on the widget", bool(resume))
    stop = find("^STOP$")
    if stop:
        tap_node(stop[0], 8)
        shot("widget_focus_stopped")
        check("STOP on the widget ends the timer", bool(find("^START$")))

place("MEDITATION", "meditation")
breathe = find("^BREATHE")
check("meditation widget on home screen", bool(breathe))
if breathe:
    tap_node(breathe[0], 6)
    shot("widget_meditation_opened")
    check("meditation widget starts breathing", bool(find("^Calm breathing$", APP)))

place("MOTIVATION", "quote")
new = find("NEW$")
check("quote widget on home screen", bool(new))
if new:
    before = quote_text()
    tap_node(new[0], 6)
    shot("widget_quote_new")
    check("NEW changes the quote", before != quote_text())

place("DAILY HABITS", "habits")
circle = find("^○$")
check("habits widget on home screen", bool(circle))
if circle:
    tap_node(circle[0], 6)
    shot("widget_habits_ticked")
    check("habit ticked from the widget", bool(find(r"HABITS +1/10")))

bound("before restart")
sh("sync")
time.sleep(45)
adb("reboot")
adb("wait-for-device")
for _ in range(60):
    if sh("getprop", "sys.boot_completed").strip() == "1":
        break
    time.sleep(5)
time.sleep(60)
sh("wm", "dismiss-keyguard")
home()
shot("after_reboot")
bound("after restart")
report.append("INFO texts after restart: " + " | ".join(n[0] for n in nodes() if n[0])[:400])
kept = False
for page in range(3):
    kept = bool(find(r"HABITS +1/10"))
    if kept:
        report.append(f"INFO widget found on home page {page + 1} after restart")
        shot("after_reboot_widget")
        break
    sh("input", "swipe", "950", "1500", "100", "1500", "200")
    time.sleep(6)
check("widget keeps the tick after a restart", kept)
open_route("habits")
shot("habits_after_reboot")

log = adb("logcat", "-d")
lines = log.splitlines()
bad = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l and APP in "\n".join(lines[i:i + 4])]
bad += [i for i, l in enumerate(lines) if re.search(r"E GlanceAppWidget|Error in Glance", l)]
check("no app crashes or widget errors in the log", not bad)
if bad:
    report += lines[bad[0]:bad[0] + 60]
open("shots/report.txt", "w").write("\n".join(report) + "\n")
print("\n".join(report))
sys.exit(1 if failed else 0)
