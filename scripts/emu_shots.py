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
    xml = _dump_xml()
    # emulator flakiness: ANR dialogs ("Pixel Launcher isn't responding") steal the
    # window focus and empty dumps happen; dismiss with Wait / retry once
    if not xml.strip() or "isn\'t responding" in xml or "isn't responding" in xml:
        m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
        if m:
            x = (int(m.group(1)) + int(m.group(3))) // 2
            y = (int(m.group(2)) + int(m.group(4))) // 2
            print(f"  dismissing ANR dialog at {x},{y}", flush=True)
            sh(f"adb shell input tap {x} {y}")
            time.sleep(4)
        else:
            time.sleep(3)
        xml = _dump_xml()
    return xml


def _dump_xml():
    sh("adb shell uiautomator dump /sdcard/ui.xml")
    return sh("adb pull /sdcard/ui.xml /tmp/ui.xml && cat /tmp/ui.xml", timeout=60)


def tap_field():
    """Tap the center of the first EditText node (robust vs hint-text lookups)."""
    xml = ui_xml()
    m = re.search(r'class="android\.widget\.EditText"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if not m:
        print("  !! no EditText node found", flush=True)
        return False
    x = (int(m.group(1)) + int(m.group(3))) // 2
    y = (int(m.group(2)) + int(m.group(4))) // 2
    print(f"  tap EditText at {x},{y}", flush=True)
    sh(f"adb shell input tap {x} {y}")
    return True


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


def tap_text_eq(text, retries=3):
    """Tap the node whose text EQUALS text (substring matching taps subtitles first)."""
    for attempt in range(retries):
        xml = ui_xml()
        for pat in (r'<node[^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
                    r'<node[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*?text="([^"]*)"'):
            for m in re.finditer(pat, xml):
                if 'text' in pat.split('bounds')[0]:
                    t, x1, y1, x2, y2 = m.groups()
                else:
                    x1, y1, x2, y2, t = m.groups()
                if t == text:
                    x = (int(x1) + int(x2)) // 2
                    y = (int(y1) + int(y2)) // 2
                    print(f"  tap exact '{t}' at {x},{y}", flush=True)
                    sh(f"adb shell input tap {x} {y}")
                    return True
        if attempt < retries - 1:
            print(f"  retry {attempt + 1} for exact: {text}", flush=True)
            time.sleep(5)
    print("  !! exact text not found:", text, flush=True)
    return False


def tap_class(cls, ci=0, retries=3):
    """Tap the ci-th node of a class name (e.g. android.widget.EditText)."""
    for attempt in range(retries):
        xml = ui_xml()
        pat = re.compile(r'<node[^>]*class="([^"]*)"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"')
        matches = [m for m in pat.finditer(xml) if m.group(1) == cls]
        if len(matches) > ci:
            m = matches[ci]
            x = (int(m.group(2)) + int(m.group(4))) // 2
            y = (int(m.group(3)) + int(m.group(5))) // 2
            print(f"  tap class '{cls}' at {x},{y}", flush=True)
            tap_at(x, y)
            return True
        print(f"  retry {attempt + 1} for class: {cls}", flush=True)
        time.sleep(5)
    print(f"  !! class not found: {cls}", flush=True)
    return False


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


def tap_desc(substr, ci=0, retries=3):
    """Tap the ci-th node whose content-desc contains substr."""
    for attempt in range(retries):
        xml = ui_xml()
        low = substr.lower()
        matches = []
        for pat in (r'<node[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"',
                    r'<node[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"[^>]*?content-desc="([^"]*)"'):
            for m in re.finditer(pat, xml):
                if pat.startswith('<node[^>]*?content-desc'):
                    desc, x1, y1, x2, y2 = m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)
                else:
                    x1, y1, x2, y2, desc = m.group(1), m.group(2), m.group(3), m.group(4), m.group(5)
                if low in desc.lower():
                    matches.append(((int(x1) + int(x2)) // 2, (int(y1) + int(y2)) // 2, desc))
            if matches:
                break
        if matches:
            x, y, desc = matches[min(ci, len(matches) - 1)]
            print(f"  tap desc '{desc}' at {x},{y} (match {ci})", flush=True)
            sh(f"adb shell input tap {x} {y}")
            return True
        if attempt < retries - 1:
            print(f"  retry {attempt + 1} for desc: {substr}", flush=True)
            time.sleep(5)
    print("  !! desc not found:", substr, flush=True)
    return False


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



def wait_net():
    """CI emulator data can take a while after boot; the app shows the network-error
    state if we launch before it is up."""
    for attempt in range(30):
        out = sh("adb shell ping -c 1 -W 2 8.8.8.8")
        if "received" in out and " 0 received" not in out and " 0 packets received" not in out:
            print("  network up", flush=True)
            return
        time.sleep(4)
    print("  !! network never came up; continuing anyway", flush=True)


def home_ready():
    """Tap through the 'could not reach the library' error state until home content
    (the search field) is on screen."""
    for attempt in range(12):
        xml = ui_xml()
        if "Find any book" in xml or "دوّر على أي كتاب" in xml:
            return True
        if not tap_text("Retry", retries=1):
            tap_text("حاول تاني", retries=1)
        time.sleep(8)
    print("  !! home never left the error state", flush=True)
    return False



def collapse_player():
    """Dismiss the expanded player overlay if it is covering the tabs."""
    xml = ui_xml()
    if "collapse" in xml:
        if tap_desc("collapse", retries=1):
            time.sleep(2)


def go_home():
    """BACK until a main tab (bottom bar / search field) is in the hierarchy; relaunch
    the app if BACK popped us out to the launcher."""
    collapse_player()
    for attempt in range(5):
        xml = ui_xml()
        if "Find any book" in xml or "دوّر على أي كتاب" in xml or 'text="Library"' in xml or 'text="المكتبة"' in xml:
            return True
        focus = sh("adb shell dumpsys activity activities | grep -i topresumedactivity")
        if PKG not in focus:
            sh(f"adb shell am start -n {PKG}/.MainActivity")
            time.sleep(8)
            home_ready()
            continue
        sh("adb shell input keyevent 4")
        time.sleep(2)
    print("  !! could not get back to a main tab", flush=True)
    sh("adb pull /sdcard/ui.xml shots/debug-gohome-uixml.txt")
    return False


def main():
    print("== install ==", flush=True)
    sh(f"adb install -r android/app/build/outputs/apk/debug/app-debug.apk", timeout=180)
    sh(f"adb shell pm grant {PKG} android.permission.POST_NOTIFICATIONS")
    # CI emulator flakiness: the Pixel Launcher ANRs in the background and its dialog
    # steals the window hierarchy; suppress background ANR dialogs and restart it clean
    sh("adb shell settings put global anr_show_background 0")
    sh("adb shell am force-stop com.google.android.apps.nexuslauncher")
    time.sleep(3)

    print("== launch: home ==", flush=True)
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(18)  # live API home rows
    ensure_app()
    home_ready()
    time.sleep(4)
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
    home_ready()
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

    print("== downloads / history / queue ==", flush=True)
    # small book: Aesop fables on LibriVox have ~1-2 min chapters - a real download finishes fast
    sh(f"adb shell am force-stop {PKG}")
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(12)
    ensure_app()
    home_ready()
    # the app may still be in Arabic here (the switch-back above is best-effort): force English
    if not find_text("Find any book", retries=1):
        print("  app not in English, switching via settings", flush=True)
        if tap_text("الإعدادات", retries=1):
            time.sleep(4)
            tap_text("English", retries=1)
            time.sleep(3)
            if not tap_text("Home", retries=1):
                tap_text("الرئيسية", retries=1)
            time.sleep(6)
            home_ready()
    if tap_text("Find any book"):
        time.sleep(1)
        sh("adb shell input text aesop")
        time.sleep(7)
        # no BACK here: with the keyboard up it only closes the IME, but if focus was
        # lost it pops the whole search screen. Results are tappable either way.
        if tap_text("Volume 1"):  # "Aesop's Fables, Volume 1" - the query text itself also matches "Aesop"
            time.sleep(9)
            # chapter 1's per-row download icon = second "Download" desc (first is the header download-all)
            if tap_desc("Download", ci=1):
                time.sleep(14)  # DownloadManager fetches a short fable through the proxy
            shot("09-details-download.png")
            tap_text("Listen")
            time.sleep(10)
            shot("10-player-offline.png")

    # library tabs: downloads + history
    go_home()
    if tap_text("Library"):
        time.sleep(4)
        if tap_text("Downloads"):
            time.sleep(5)
        shot("11-library-downloads.png")
        if tap_text("History"):
            time.sleep(3)
        shot("12-library-history.png")
        # open the first history entry, play, show the queue
        xml = ui_xml()
        if tap_text("ago") or tap_text("now"):
            time.sleep(8)
            tap_text("Listen")
            time.sleep(10)
            if tap_text("Up next"):
                time.sleep(2)
            shot("13-player-queue.png")

    print("== paste link ==", flush=True)
    # a small real MP3 on a non-catalog host: proves extraction + direct playback end to end
    sh(f"adb shell am force-stop {PKG}")
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(12)
    ensure_app()
    home_ready()
    if tap_desc("Menu") or tap_desc("القائمة"):
        time.sleep(2)
        if tap_text("Paste a link") or tap_text("الصق لينك"):
            time.sleep(2)
            if tap_class("android.widget.EditText"):
                time.sleep(3)  # let the keyboard fully open or the first chars are eaten
                url = "https://samplelib.com/lib/preview/mp3/sample-9s.mp3"
                for attempt in range(2):
                    for i in range(0, len(url), 12):  # chunked: long single inputs drop chars
                        sh("adb shell input text " + url[i:i + 12])
                        time.sleep(0.6)
                    time.sleep(1)
                    xml = ui_xml()
                    m = re.search(r'<node[^>]*class="android\.widget\.EditText"[^>]*text="([^"]*)"', xml) or re.search(r'<node[^>]*text="([^"]*)"[^>]*class="android\.widget\.EditText"', xml)
                    typed = m.group(1) if m else ""
                    print(f"  field contains: {typed}", flush=True)
                    if typed == url:
                        break
                    print("  mistyped, clearing and retrying", flush=True)
                    sh("adb shell 'for i in $(seq 60); do input keyevent 67; done'")
                    time.sleep(1)
                sh("adb shell input keyevent 4")  # close keyboard so the button is visible
                time.sleep(1)
                if tap_text("Bring the book"):
                    time.sleep(16)  # HEAD check + details render
                    shot("14-paste-link.png")
                    if tap_text("Listen"):
                        time.sleep(10)
                        shot("15-link-player.png")
        else:
            print("  !! paste link entry not found in drawer", flush=True)
    else:
        print("  !! menu button not found", flush=True)

    print("== dark mode ==", flush=True)
    sh(f"adb shell am force-stop {PKG}")
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(12)
    ensure_app()
    home_ready()
    # the app may still be in Arabic: the taps below try both languages
    if tap_text("Settings", retries=1) or tap_text("الإعدادات", retries=1):
        time.sleep(4)
        shot("16-settings-light.png")
        if tap_text_eq("Dark", retries=2) or tap_text_eq("غامق", retries=2):
            time.sleep(4)
            shot("17-settings-dark.png")
            if tap_text("Library", retries=1) or tap_text("المكتبة", retries=1):
                time.sleep(4)
                if tap_text("History", retries=1) or tap_text("السجل", retries=1):
                    time.sleep(3)
                if tap_text("ago", retries=1) or tap_text("now", retries=1) or tap_text("من ", retries=1) or tap_text("دلوقتي", retries=1):
                    time.sleep(8)
                    shot("18-details-dark.png")
                    if tap_text("Listen", retries=1) or tap_text("استمع", retries=1):
                        time.sleep(12)
                        shot("19-player-dark.png")
            go_home()
            shot("20-home-dark.png")
            # back to light for the next run
            if tap_text("Settings", retries=1) or tap_text("الإعدادات", retries=1):
                time.sleep(4)
                tap_text_eq("Light", retries=2) or tap_text_eq("فاتح", retries=2)
                time.sleep(3)
        else:
            print("  !! dark chip not found in settings", flush=True)
    else:
        print("  !! settings tab not found", flush=True)

    print("== launcher icon ==", flush=True)
    sh("adb shell input keyevent 3")  # HOME
    time.sleep(3)
    shot("21a-launcher-fresh.png")
    # icon can render a placeholder plate right after install; force a settle
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(4)
    sh("adb shell input keyevent 3")  # HOME again
    time.sleep(10)
    shot("21-launcher.png")
    sh(f"adb shell am start -n {PKG}/.MainActivity")
    time.sleep(4)

    print("== arabic search + cancel ==", flush=True)
    go_home()
    time.sleep(1)
    tap_text_eq("Search")
    time.sleep(2)
    sh("curl -sL -o /tmp/adbkeyboard.apk https://github.com/senzhk/ADBKeyBoard/raw/master/ADBKeyboard.apk", timeout=120)
    print("  adbkb size:", sh("stat -c %s /tmp/adbkeyboard.apk"), flush=True)
    print("  install:", sh("adb install -r /tmp/adbkeyboard.apk 2>&1", timeout=120), flush=True)
    time.sleep(5)
    print("  pkg:", sh("adb shell pm list packages | grep -i adb"), flush=True)
    print("  enable:", sh("adb shell ime enable com.android.adbkeyboard/.AdbIME 2>&1"), flush=True)
    time.sleep(2)
    print("  enable retry:", sh("adb shell ime enable com.android.adbkeyboard/.AdbIME 2>&1"), flush=True)
    print("  set:", sh("adb shell ime set com.android.adbkeyboard/.AdbIME 2>&1"), flush=True)
    time.sleep(1)
    print("  ime list:", sh("adb shell ime list -s 2>&1"), flush=True)
    print("  default ime:", sh("adb shell settings get secure default_input_method"), flush=True)
    tap_field()
    time.sleep(2)
    sh("adb shell am broadcast -a ADB_INPUT_TEXT --es msg 'احمد خالد توفيق' -p com.android.adbkeyboard")
    time.sleep(6)
    xml_chk = ui_xml()
    if "احمد" not in xml_chk:
        print("  plain broadcast missed; trying B64 variant", flush=True)
        b64 = sh("printf '%s' 'احمد خالد توفيق' | base64")
        sh(f"adb shell am broadcast -a ADB_INPUT_B64 --es data '{b64}' -p com.android.adbkeyboard")
        time.sleep(6)
    xml_now = ui_xml()
    print("  arabic text present in ui:", ("احمد" in xml_now), flush=True)
    shot("23-search-arabic.png")
    tap_text_eq("Cancel")
    time.sleep(3)
    shot("24-after-cancel-arabic.png")
    print("  app pid after arabic cancel:", sh("adb shell pidof app.whispers") or "NONE (crashed?)", flush=True)
    sh("adb logcat -d -t 6000 > shots/logcat.txt")

    print("== cancel crash repro ==", flush=True)
    go_home()
    time.sleep(1)
    tap_text_eq("Search")
    time.sleep(2)
    tap_text("Find any book")
    time.sleep(1)
    sh("adb shell input text atomic")
    time.sleep(6)
    tap_text_eq("Cancel")
    time.sleep(3)
    shot("22-after-cancel.png")
    print("  app pid after cancel:", sh("adb shell pidof app.whispers") or "NONE (crashed?)", flush=True)

    print("== done ==", flush=True)
    return 0


if __name__ == "__main__":
    sys.exit(main())
