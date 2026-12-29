"""Abre o Nexora num emulador, passa pelas telas, tira prints e procura erros."""
import re, subprocess, time, pathlib

out = pathlib.Path("prints"); out.mkdir(exist_ok=True)
PKG = "com.neh.nexora"

def adb(*a, raw=False):
    r = subprocess.run(["adb", *a], capture_output=True)
    return r.stdout if raw else r.stdout.decode("utf-8", "replace")

def shot(name):
    (out / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True))

def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/u.xml")
    xml = adb("shell", "cat", "/sdcard/u.xml")
    found = []
    for n in re.finditer(r'<node [^>]*?text="([^"]*)"[^>]*?content-desc="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml):
        t, d, x1, y1, x2, y2 = n.groups()
        found.append((t or d, int(x1), int(y1), int(x2), int(y2)))
    return found

def swipe(y1, y2, ms=400):
    """Posições em fração da altura, porque a resolução muda durante o teste."""
    sizes = re.findall(r"(\d+)x(\d+)", adb("shell", "wm", "size"))
    w, h = map(int, sizes[-1])
    adb("shell", "input", "swipe", str(w // 2), str(int(h * y1)), str(w // 2), str(int(h * y2)), str(ms))

def tap(label, scroll=6, last=False):
    for _ in range(scroll + 1):
        hits = [n for n in nodes() if label.lower() in n[0].lower()]
        if hits:
            _, x1, y1, x2, y2 = hits[-1 if last else 0]
            adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
            time.sleep(2.5)
            print("ok  ", label)
            return True
        swipe(0.67, 0.29, 400)
        time.sleep(1.5)
    print("NAO ACHEI", label)
    return False

def down():
    swipe(0.71, 0.21, 400); time.sleep(1.5)

def start():
    adb("shell", "am", "start", "-n", f"{PKG}/.MainActivity"); time.sleep(5)

def toggle(label):
    for n in nodes():
        if n[0].startswith(label):
            adb("shell", "input", "tap", "950", str((n[2] + n[4]) // 2 + 20)); time.sleep(2)
            return
    print("NAO ACHEI", label)

def shizuku():
    path = adb("shell", "pm", "path", "moe.shizuku.privileged.api").strip()
    lib = path.split(":", 1)[1].rsplit("/", 1)[0] + "/lib/x86_64/libshizuku.so"
    print(adb("shell", lib)[-600:]); time.sleep(5)

adb("shell", "appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow")
adb("logcat", "-c")
shizuku()
start(); tap("PULAR")
tap("permitir o Shizuku", scroll=3)
tap("Allow all the time", scroll=0) or tap("Allow", scroll=0); time.sleep(4)
tap("Jogos", last=True); tap("ADICIONAR APP"); tap("Settings", scroll=4) ; tap("Settings", scroll=2)
tap("Monitor flutuante", scroll=4); toggle("Monitor flutuante"); shot("01-perfil")
for _ in range(5): swipe(0.25, 0.79, 200)
tap("JOGAR", scroll=2); time.sleep(8)
adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://example.com"); time.sleep(8)
shot("02-monitor")
for i, temp in enumerate((390, 410, 430)):
    adb("shell", "dumpsys", "battery", "set", "temp", str(temp)); time.sleep(5); shot("02-calor%d" % i)
adb("shell", "dumpsys", "battery", "reset"); time.sleep(3)
adb("shell", "input", "tap", "295", "280"); time.sleep(6); shot("03-menu")
adb("shell", "input", "tap", "425", "600"); time.sleep(3); shot("04-fechado")
adb("shell", "settings", "put", "system", "accelerometer_rotation", "0")
adb("shell", "settings", "put", "system", "user_rotation", "1"); time.sleep(6); shot("05-deitado")
adb("shell", "input", "tap", "295", "270"); time.sleep(6); shot("06-menu-deitado")

log = adb("logcat", "-d")
lines = log.splitlines()
crash = [l for i, l in enumerate(lines) if any("FATAL EXCEPTION" in x for x in lines[max(0, i - 25):i + 1]) and "AndroidRuntime" in l]
(out / "erros.txt").write_text("\n".join(crash))
print("LINHAS DE ERRO:", len(crash))
print("\n".join(crash[:60]))
