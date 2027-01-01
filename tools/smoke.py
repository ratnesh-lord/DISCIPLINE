"""Emulator smoke test: opens each screen, pins each widget, fails on any crash."""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

APP = "com.discipline.app"
WIDGETS = ["NOFAP STREAK", "DASHBOARD", "FOCUS TIMER", "MEDITATION", "DAILY HABITS", "MOTIVATION"]
os.makedirs("shots", exist_ok=True)
report = []


def adb(*args, binary=False):
    r = subprocess.run(["adb", *args], capture_output=True)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def shot(name):
    with open(f"shots/{name}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p", binary=True))


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    try:
        root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml", binary=True))
    except ET.ParseError:
        return []
    out = []
    for n in root.iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        out.append((n.get("text") or "", n.get("package"), (x1 + x2) // 2, (y1 + y2) // 2))
    return out


def tap(x, y):
    adb("shell", "input", "tap", str(x), str(y))


def swipe_up():
    adb("shell", "input", "swipe", "540", "1700", "540", "1100", "600")
    time.sleep(1)


def open_route(route):
    adb("shell", "am", "start", "-n", f"{APP}/.MainActivity", "-d", f"discipline://{route}")
    time.sleep(4)


def pin(index, title):
    open_route("home")
    open_route("widgets")
    for _ in range(25):
        now = nodes()
        heading = [n for n in now if n[0].startswith(title)]
        if heading:
            below = [n for n in now if n[0] == "Add to home screen" and n[3] > heading[0][3] and n[3] < 2150]
            if below:
                tap(below[0][2], below[0][3])
                time.sleep(3)
                ok = [n for n in nodes() if n[1] != APP and re.match(r"(?i)^(add|add automatically|add to home screen)$", n[0])]
                if not ok:
                    shot(f"pin_failed_{index}")
                    report.append("dialog texts: " + ", ".join(n[0] for n in nodes() if n[0])[:300])
                    return False
                tap(ok[-1][2], ok[-1][3])
                time.sleep(3)
                return True
        swipe_up()
    return False


# Let the freshly booted launcher settle, and keep system "not responding" pop-ups off the screen.
adb("shell", "settings", "put", "global", "hide_error_dialogs", "1")
time.sleep(90)
adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(10)
adb("install", "-r", "-g", sys.argv[1])
adb("logcat", "-c")
for route in ["home", "streak", "focus", "meditate", "habits", "urge"]:
    open_route(route)
    shot(route)
    if not adb("shell", "pidof", APP).strip():
        report.append(f"NOT RUNNING after opening {route}")

for i, title in enumerate(WIDGETS):
    report.append(f"pin {title}: {'ok' if pin(i, title) else 'FAILED'}")

# Start a timer so the focus widget shows a live countdown.
open_route("focus")
for _ in range(5):
    found = [n for n in nodes() if n[0].startswith("Pomodoro")]
    if found:
        tap(found[0][2], found[0][3])
        break
    swipe_up()
time.sleep(3)
open_route("breathe5")
shot("session")

adb("shell", "input", "keyevent", "KEYCODE_HOME")
time.sleep(5)
for page in range(5):
    shot(f"launcher{page}")
    adb("shell", "input", "swipe", "900", "1200", "150", "1200", "250")
    time.sleep(3)

bound = len(re.findall(r"provider=.*" + re.escape(APP), adb("shell", "dumpsys", "appwidget")))
log = adb("logcat", "-d")
problems = [l for l in log.splitlines() if re.search(r"FATAL EXCEPTION|E AndroidRuntime|E GlanceAppWidget|Error in Glance", l)]
report.append(f"widget provider lines in dumpsys: {bound}")
report.append(f"crash or widget error lines: {len(problems)}")
if problems:
    start = log.splitlines().index(problems[0])
    report += log.splitlines()[start:start + 60]
open("shots/report.txt", "w").write("\n".join(report) + "\n")
print("\n".join(report))
sys.exit(1 if problems or any("NOT RUNNING" in r for r in report) else 0)
