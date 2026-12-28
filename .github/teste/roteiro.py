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

adb("shell", "appops", "set", PKG, "SYSTEM_ALERT_WINDOW", "allow")
adb("logcat", "-c")
start(); shot("01-tutorial")
tap("PULAR"); shot("02-inicio")
tap("Fortnite", last=True); shot("03-fortnite"); down(); shot("04-fortnite-extras")
tap("Jogos", last=True); shot("05-jogos")
tap("ADICIONAR APP"); shot("06-adicionar")
tap("Chrome", scroll=4) or tap("Settings", scroll=4); shot("07-biblioteca")
tap("Sem partidas gravadas"); shot("08-perfil")
tap("Monitor flutuante"); 
# o interruptor fica à direita do texto
for n in nodes():
    if n[0].startswith("Monitor flutuante"):
        adb("shell", "input", "tap", "900", str((n[2] + n[4]) // 2 + 20)); time.sleep(2)
shot("09-perfil-baixo")
start()
for _ in range(5): swipe(0.25, 0.79, 200)
time.sleep(1.5)
tap("JOGAR", scroll=2); time.sleep(8); shot("10-jogando"); time.sleep(20)
start(); time.sleep(3); shot("11-depois")
down(); down(); shot("12-historico")
tap("headline-inexistente", scroll=0)
tap(" s · sem FPS", scroll=1); shot("13-sessao"); tap("OK", scroll=0)
tap("Celular", last=True); shot("14-celular")
tap("Ajustes", last=True); shot("15-ajustes"); down(); down(); shot("16-ajustes-monitor")
tap("Jogos", last=True); tap("DIAGN"); time.sleep(3); shot("17-diagnostico")

# ---------------- com Shizuku
def shizuku():
    path = adb("shell", "pm", "path", "moe.shizuku.privileged.api").strip()
    if not path:
        print("NAO ACHEI Shizuku instalado"); return False
    lib = path.split(":", 1)[1].rsplit("/", 1)[0] + "/lib/x86_64/libshizuku.so"
    print(adb("shell", lib)[-600:]); time.sleep(5)
    return True

if shizuku():
    adb("shell", "am", "force-stop", PKG); start()
    tap("Início", last=True)
    tap("permitir o Shizuku", scroll=2); time.sleep(2); shot("20-permissao")
    tap("Allow all the time", scroll=0) or tap("Allow", scroll=0); time.sleep(4); shot("21-conectado")
    # Configurações rola de verdade, então serve de "jogo" para medir quadros
    tap("Jogos", last=True); tap("ADICIONAR APP"); tap("Settings", scroll=4)
    tap("Settings", scroll=2, last=False)
    tap("Monitor flutuante", scroll=4)
    for n in nodes():
        if n[0].startswith("Monitor flutuante"):
            adb("shell", "input", "tap", "900", str((n[2] + n[4]) // 2 + 20)); time.sleep(2)
    for _ in range(5): swipe(0.25, 0.79, 200)
    time.sleep(1.5)
    tap("JOGAR", scroll=2); time.sleep(6)
    for i in range(40):
        swipe(0.67, 0.38, 300)
        swipe(0.38, 0.67, 300)
        if i == 20: shot("22-medindo")
    start(); time.sleep(4); down(); down(); shot("23-historico")
    tap(" s · ", scroll=2); shot("24-sessao"); tap("OK", scroll=0)
    tap("Jogos", last=True); tap("DIAGN"); time.sleep(4); shot("25-diagnostico"); tap("OK", scroll=0)
    tap("PROCESSOS"); time.sleep(5); shot("26-processos"); adb("shell", "input", "keyevent", "4"); time.sleep(1)
    tap("Fortnite", last=True); tap("Recomendado"); tap("APLICAR E", scroll=6); time.sleep(10); shot("27-aplicar")
    tap("OK", scroll=0); start(); tap("Fortnite", last=True); tap("VER RELAT", scroll=10); shot("28-relatorio"); tap("OK", scroll=0)
    tap("RESTAURAR PADR", scroll=4); time.sleep(6); shot("29-restaurado")
    (out / "tela.txt").write_text(adb("shell", "wm", "size") + adb("shell", "wm", "density")
                                  + adb("shell", "dumpsys", "SurfaceFlinger", "--list")[:1500])

log = adb("logcat", "-d")
reads = [l.split("Nexora  : ")[-1] for l in log.splitlines() if "leitura " in l and "Nexora" in l]
print("LEITURAS:", len(reads))
print("\n".join("LEITURA " + r for r in reads[-45:]))
lines = log.splitlines()
crash = [l for i, l in enumerate(lines) if any("FATAL EXCEPTION" in x for x in lines[max(0, i - 25):i + 1]) and "AndroidRuntime" in l]
(out / "erros.txt").write_text("\n".join(crash))
print("LINHAS DE ERRO:", len(crash))
print("\n".join(crash[:60]))
