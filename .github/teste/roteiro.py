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
adb("shell", "dumpsys", "battery", "unplug")
adb("shell", "dumpsys", "battery", "set", "level", "80")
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
time.sleep(25)
start(); tap("Entendi", scroll=0); tap("Jogos", last=True); tap("Settings", scroll=4)
tap("29/12", scroll=8) or tap("30/12", scroll=2); shot("03-partida")
tap("Cartão da Luli", scroll=0) or tap("CARTÃO DA LULI", scroll=0); time.sleep(3); shot("04-cartao")
tap("Compartilhar", scroll=0) or tap("COMPARTILHAR", scroll=0); time.sleep(5); shot("05-enviar")
adb("shell", "input", "keyevent", "4"); time.sleep(2)
start(); tap("Ajustes", last=True); tap("Tamanho da Luli", scroll=6); swipe(0.7, 0.4, 500); shot("06-tamanho")

def estado(nome):
    sus = re.findall(r"suspended=(\w+)", adb("shell", "dumpsys", "package", "com.exemplo.vitima"))[:1]
    get = lambda *k: adb("shell", "settings", "get", *k).strip()
    print("ESTADO", nome, "| pausado:", sus, "| tela:", adb("shell", "wm", "size").strip().replace("\n", " / "),
          "| bt:", get("global", "bluetooth_on"), "| dnd:", get("global", "zen_mode"),
          "| dados:", get("global", "mobile_data"), "| scan:", get("global", "wifi_scan_always_enabled"),
          "| min_hz:", get("system", "min_refresh_rate"),
          "| local:", adb("shell", "cmd", "location", "is-location-enabled").strip())

def topo():
    for _ in range(6): swipe(0.3, 0.85, 200)
    time.sleep(1)

adb("shell", "am", "force-stop", PKG); start()
tap("Fortnite", last=True); estado("antes")
tap("MODO EXTREMO", scroll=8); shot("07-extremo-itens")
tap("Continuar", scroll=0); shot("08-extremo-aviso")
tap("Ligar", scroll=0, last=True); time.sleep(25); shot("09-extremo-ligado"); estado("extremo")
tap("OK", scroll=0, last=True); topo(); shot("10-faixa")
tap("DESCONGELAR", scroll=2); time.sleep(25); estado("depois do extremo"); shot("11-voltou")

tap("MODO COMPETI", scroll=8); tap("Vitima", scroll=3); shot("12-competicao-apps")
tap("Ativar", scroll=0, last=True); time.sleep(12); estado("competicao")
tap("OK", scroll=0, last=True); topo(); tap("VOLTAR TUDO", scroll=2); time.sleep(12); estado("depois da competicao")

tap("Laboratório da Luli", scroll=8); shot("13-laboratorio")
adb("shell", "am", "force-stop", PKG)

# Check-up, alerta de calor, ping, bateria e gráfico ao vivo
adb("shell", "dumpsys", "battery", "set", "temp", "385")
start(); tap("Jogos", last=True); tap("Settings", scroll=4); tap("LABORAT", scroll=4); shot("14-lab-settings")
tap("Testar", scroll=2); shot("15-checkup")
tap("Jogar assim mesmo", scroll=0); time.sleep(8)
adb("shell", "am", "start", "-a", "android.intent.action.VIEW", "-d", "https://example.com"); time.sleep(8)
adb("shell", "dumpsys", "battery", "set", "temp", "410"); time.sleep(3); shot("16-alerta")
adb("shell", "dumpsys", "battery", "set", "level", "77")
hud = re.search(r"mAttrs=.*?\{\((\d+),(\d+)\)", adb("shell", "dumpsys", "window", "windows").split("com.neh.nexora}")[-1])
print("HUD", hud.groups() if hud else None)
x, y = (int(hud.group(1)), int(hud.group(2))) if hud else (157, 21)
adb("shell", "input", "tap", str(x + 60), str(y + 180)); time.sleep(4); shot("17-menu")
time.sleep(100)
start(); time.sleep(3); shot("18-lab-resultado")
tap("VOLTAR", scroll=6); tap("29/12", scroll=8) or tap("30/12", scroll=2); shot("19-partida-bateria")
tap("OK", scroll=0, last=True)
adb("shell", "dumpsys", "battery", "reset")

tap("Ajustes", last=True); tap("Ver novidades", scroll=10); time.sleep(3); shot("20-novidades")
tap("BORA JOGAR", scroll=0)
adb("shell", "cmd", "statusbar", "add-tile", f"{PKG}/{PKG}.ShizukuTile"); time.sleep(2)
adb("shell", "cmd", "statusbar", "expand-settings"); time.sleep(3); shot("21-atalho")
adb("shell", "cmd", "statusbar", "collapse")

log = adb("logcat", "-d")
lines = log.splitlines()
crash = [l for i, l in enumerate(lines) if any("FATAL EXCEPTION" in x for x in lines[max(0, i - 25):i + 1]) and "AndroidRuntime" in l]
(out / "erros.txt").write_text("\n".join(crash))
print("LINHAS DE ERRO:", len(crash))
print("\n".join(crash[:60]))
