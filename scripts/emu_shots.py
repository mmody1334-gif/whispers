#!/usr/bin/env python3
"""Boot whispers on the emulator, walk the real flow, screenshot each screen.

Flow: home (live API) -> search "atomic habits" -> first result -> details -> Listen -> player.
Then switch system locale to Arabic and re-shoot home for the RTL pass.
Tolerant: every step logs and continues so a flaky tap never kills the whole run.
"""
import os
import re
import subprocess
import sys
import time

PKG = "app.whispers"
OUT = "shots"
os.makedirs(OUT, exist_ok=True)


def sh(cmd, timeout=60):
    print("+", cmd, flush=True)
    try:
        return subprocess.run(cmd, shell=True, capture_output=True, text=True, timeout=timeout).stdout.strip()
    except subprocess.TimeoutExpired:
        print("  (timeout)", flush=True)
        return ""


def shot(name, wait_before=0):
    if wait_before:
        time.sleep(wait_before)
    sh(f"adb shell screencap -p /sdcard/{name}")
    sh(f"adb pull /sdcard/{name} {OUT}/{name}")
    print("saved", name, flush=True)


def ui_xml():
    sh("adb shell uiautomator dump /sdcard/ui.xml")
    return sh("adb pull /sdcard/ui.xml /tmp/ui.xml && cat /tmp/ui.xml", timeout=60)


def find_text(substr, retries=3):
    for attempt in range(retries):
        r = _find_text_once(substr)
        if r:
            return r
        if attempt < retries - 1:
            time.sleep(5)
    return None


def _find_text_once(substr):
    """Return (cx, cy, y_bottom, text) of the first visible node whose text contains substr."""
    xml = ui_xml()
    low = substr.lower()
    for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        if low in m.group(1).lower():
            x = (int(m.group(2)) + int(m.group(4))) // 2
            y = (int(m.group(3)) + int(m.group(5))) // 2
            return (x, y, int(m.group(5)), m.group(1))
    return None


def tap_at(x, y):
    print(f"  tap at {x},{y}", flush=True)
    sh(f"adb shell input tap {x} {y}")


def tap_text(substr, ci=0, retries=3):
    for attempt in range(retries):
        if _tap_text_once(substr):
            return True
        if attempt < retries - 1:
            print(f"  retry {attempt + 1}/{retries - 1} for: {substr}", flush=True)
            time.sleep(5)
    return False


def _tap_text_once(substr):
    """Tap the center of the first visible node whose text contains substr (case-insensitive)."""
    xml = ui_xml()
    low = substr.lower()
    best = None
    for m in re.finditer(r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        text = m.group(1)
        if low in text.lower():
            x = (int(m.group(2)) + int(m.group(4))) // 2
            y = (int(m.group(3)) + int(m.group(5))) // 2
            best = (x, y, text)
            break
    # also try the reverse attribute order (text after bounds)
    if not best:
        for m in re.finditer(r'<node[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*?text="([^"]*)"', xml):
            text = m.group(5)
            if low in text.lower():
                x = (int(m.group(1)) + int(m.group(3))) // 2
                y = (int(m.group(2)) + int(m.group(4))) // 2
                best = (x, y, text)
                break
    if not best:
        print("  !! node not found:", substr, flush=True)
        return False
    x, y, text = best
    print(f"  tap '{text}' at {x},{y}", flush=True)
    sh(f"adb shell input tap {x} {y}")
    return True


def ensure_app():
    """Fail loudly if the app is not in the foreground (e.g. crashed on launch) -
    a screenshot of the launcher must never pass as an app screenshot."""
    for attempt in range(3):
        focus = sh("adb shell dumpsys activity activities | grep -i topresumedactivity")
        if PKG in focus:
            return
        print(f"  !! app not in foreground (attempt {attempt + 1}), relaunching. focus: {focus[:160]}", flush=True)
        sh(f"adb shell am start -n {PKG}/.MainActivity")
        time.sleep(8)
    print("FATAL: app never came to foreground - likely crashed on launch", flush=True)
    sys.exit(1)


def main():
    print("== install ==", flush=True)
    sh(f"adb install -r android/app/build/outputs/apk/debug/app-debug.apk", timeout=180)
    sh(f"adb shell pm grant {PKG} android.permission.POST_NOTIFICATIONS")

    print("== launch: home ==", flush=True)
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(18)  # live API home rows
    ensure_app()
    shot("01-home.png")

    print("== search ==", flush=True)
    if tap_text("Find any book"):
        time.sleep(1)
        sh("adb shell input text atomic")
        time.sleep(7)  # debounce + live search
        xml = ui_xml()
        if "Retry" in xml:  # transient network blip on the emulator
            tap_text("Retry")
            time.sleep(7)
        shot("02-search.png")
        sh("adb shell input keyevent 4")  # close keyboard
        time.sleep(1)

        print("== details ==", flush=True)
        if tap_text("Atomic Habits"):
            time.sleep(9)  # details fetch incl. chapter list
            shot("03-details.png")

            print("== player ==", flush=True)
            if tap_text("Listen"):
                time.sleep(14)  # player + buffering
                shot("04-player.png")

    print("== arabic home ==", flush=True)
    # the app's language is chosen in Settings (fully EN or fully AR, never mixed)
    sh(f"adb shell am force-stop {PKG}")  # restart clean on Home
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(14)
    ensure_app()
    if tap_text("Settings"):
        time.sleep(4)
        if tap_text("العربية"):
            time.sleep(4)
        shot("05-settings-ar.png")
        if tap_text("الرئيسية"):
            time.sleep(9)
        shot("06-home-ar.png")

        print("== arabic novel (archive row) ==", flush=True)
        # the Arabic row is first on home; tap the first book under its title
        found = find_text("روايات عربية")
        if not found:
            # EN label fallback if the toggle did not stick
            found = find_text("Arabic novels")
        if found:
            _, ty, ybottom, t = found
            print(f"  arabic row title '{t}' bottom at {ybottom}", flush=True)
            wm = sh("adb shell wm size")
            width = 1080
            m = re.search(r'(\d+)x(\d+)', wm)
            if m:
                width = int(m.group(1))
            tap_at(width - 140, ybottom + 264)  # RTL: first card sits at the right edge
            time.sleep(9)  # details fetch incl. chapter list
            # confirm we are on details by its listen button
            xml = ui_xml()
            if "استمع" in xml or "Listen" in xml:
                shot("07-details-ar-novel.png")
                if tap_text("استمع"):
                    time.sleep(14)
                    shot("08-player-ar-novel.png")
            else:
                print("  !! first book tap did not open details", flush=True)
        else:
            print("  !! arabic row not found on home", flush=True)

        # back to home, then leave the app in English for the next run
        sh("adb shell input keyevent 4")
        time.sleep(2)
        sh("adb shell input keyevent 4")
        time.sleep(2)
        if tap_text("الإعدادات"):
            time.sleep(4)
            tap_text("English")
            time.sleep(3)

    print("== done ==", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
