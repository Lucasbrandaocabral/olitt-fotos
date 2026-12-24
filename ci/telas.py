"""Usa o app num emulador, como uma pessoa usaria, e salva prints de cada tela em ./telas."""
import json, os, re, subprocess, sys, threading, time, urllib.request, urllib.parse
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import xml.etree.ElementTree as ET
from PIL import Image, ImageDraw
import random, io

PKG = "com.olitt.fotos"
os.makedirs("telas", exist_ok=True)
log = open("telas/log.txt", "w")
def say(*a):
    print(*a, flush=True); print(*a, file=log, flush=True)
def adb(*a, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=180)
    if ok and r.returncode: say("adb", a, r.stderr.decode()[-300:])
    return r.stdout
def sh(c): return adb("shell", c).decode(errors="replace")
n = [0]
def shot(name):
    n[0] += 1; time.sleep(1.2)
    open(f"telas/{n[0]:02d}-{name}.png", "wb").write(adb("exec-out", "screencap", "-p")); say("print", name)
def nodes():
    for _ in range(4):
        sh("uiautomator dump /sdcard/ui.xml >/dev/null 2>&1")
        x = adb("exec-out", "cat", "/sdcard/ui.xml").decode(errors="replace")
        try: return list(ET.fromstring(x).iter("node"))
        except ET.ParseError: time.sleep(1)
    return []
def find(text, exact=False, last=False):
    for e in (reversed(nodes()) if last else nodes()):
        for v in (e.get("text", ""), e.get("content-desc", "")):
            if v and (v == text if exact else text.lower() in v.lower()):
                l, t, r, b = map(int, re.findall(r"\d+", e.get("bounds")))
                return (l + r) // 2, (t + b) // 2
def wait(text, secs=25, exact=False, last=False):
    end = time.time() + secs
    while time.time() < end:
        p = find(text, exact, last)
        if p: return p
        time.sleep(1)
    say("NAO ACHEI:", text); shot("erro"); say([e.get("text") or e.get("content-desc") for e in nodes() if e.get("text") or e.get("content-desc")])
    raise SystemExit(1)
def tap(text, **k):
    x, y = wait(text, **k); sh(f"input tap {x} {y}"); time.sleep(1.2)

# ---- servidor falso, com as mesmas rotas do app
store = {}
class H(BaseHTTPRequestHandler):
    def log_message(self, *a): pass
    def reply(self, body, code=200):
        b = body.encode(); self.send_response(code); self.send_header("Content-Length", str(len(b))); self.end_headers(); self.wfile.write(b)
    def q(self):
        u = urllib.parse.urlparse(self.path); return u.path, {k: v[0] for k, v in urllib.parse.parse_qs(u.query).items()}
    def do_GET(self):
        p, q = self.q()
        if p == "/ping": return self.reply(json.dumps({"app": "olitt-fotos", "name": "Motorola_da_casa"}))
        if self.headers.get("X-Olitt-Pin") != "123456": return self.reply("PIN", 401)
        if p == "/list": return self.reply(json.dumps([[a, m, s] for (a, m), s in store.items()]))
        if p == "/has": return self.reply("yes" if store.get((q["album"], q["name"])) == int(q["size"]) else "no")
        self.reply("ok")
    def do_PUT(self):
        p, q = self.q(); data = self.rfile.read(int(self.headers["Content-Length"])); store[(q["album"], q["name"])] = len(data); self.reply("salvo")
threading.Thread(target=ThreadingHTTPServer(("0.0.0.0", 8765), H).serve_forever, daemon=True).start()

# ---- fotos de mentira
def fake(seed, w=1200, h=900):
    r = random.Random(seed); sky = tuple(r.randint(90, 250) for _ in range(3)); im = Image.new("RGB", (w, h), sky); d = ImageDraw.Draw(im)
    x = r.randint(100, w - 300); d.ellipse((x, 80, x + 200, 280), fill=(255, 235, 170))
    for i in range(3):
        c = tuple(int(v * (0.75 - i * 0.2)) for v in sky); y = h * (0.5 + i * 0.15)
        d.polygon([(0, h), (0, y + r.randint(-80, 80)), (w * .3, y - r.randint(0, 160)), (w * .6, y + r.randint(0, 80)), (w, y - r.randint(0, 120)), (w, h)], fill=c)
    b = io.BytesIO(); im.save(b, "JPEG", quality=85); return b.getvalue()
def make():
    for folder, count in (("DCIM/Camera", 420), ("Pictures/WhatsApp Images", 160), ("Pictures/Screenshots", 40)):
        d = "fotos/" + folder; os.makedirs(d, exist_ok=True)
        for i in range(count):
            f = f"{d}/IMG_{i:04d}.jpg"; open(f, "wb").write(fake(folder + str(i))); t = time.time() - i * 7200; os.utime(f, (t, t))
make()
for top in ("DCIM/Camera", "Pictures/WhatsApp Images", "Pictures/Screenshots"):
    sh(f"mkdir -p '/sdcard/{top}'"); adb("push", "-a", f"fotos/{top}/.", f"/sdcard/{top}/")
sh("content call --uri content://media --method scan_volume --arg external_primary"); time.sleep(8)
def grant():
    for p in ("READ_EXTERNAL_STORAGE", "ACCESS_MEDIA_LOCATION"): sh(f"pm grant {PKG} android.permission.{p}")
def start(): sh(f"am start -W -n {PKG}/.MainActivity"); time.sleep(3)

# ---- celular que envia
adb("install", "-r", sys.argv[1]); grant(); sh("svc wifi enable"); start()
wait("Enviar as fotos"); shot("inicio")
tap("Enviar as fotos"); wait("PIN"); shot("conectar")
tap("Endereço do servidor"); sh("input text 10.0.2.2"); tap("PIN (aparece"); sh("input text 123456"); sh("input keyevent 4"); time.sleep(1)
tap("Conectar", exact=True, last=True); wait("O que você quer"); shot("escolha")
tap("Só as que eu escolher"); wait("Marcar todas"); time.sleep(4); shot("fotos")
# segurar e arrastar
size = re.search(r"(\d+)x(\d+)", sh("wm size")); W, Hh = int(size[1]), int(size[2])
y0 = int(Hh * .36); x0 = int(W * .12)
sh(f"input motionevent DOWN {x0} {y0}"); time.sleep(1)
for i in range(1, 9): sh(f"input motionevent MOVE {int(x0 + (W*.75) * i / 8)} {int(y0 + Hh * .22 * i / 8)}")
shot("arrastando"); sh(f"input motionevent UP {int(W*.87)} {int(Hh*.58)}"); time.sleep(1)
marked = [e.get("text") for e in nodes() if (e.get("text") or "").isdigit()]; say("selecionadas ao arrastar:", marked)
tap("Enviar", exact=True); t0 = time.time()
while len(store) < 9 and time.time() - t0 < 40: time.sleep(.2)
say("9 fotos em %.1fs" % (time.time() - t0)); time.sleep(3); say("recebidas pelo servidor:", len(store)); shot("guardadas")
tap("Álbuns", exact=True, last=True); time.sleep(3); shot("albuns")
x, y = wait("Abrir álbum Screenshots", 3) if find("Abrir álbum Screenshots") else (int(W * .28), int(Hh * .62))
sh(f"input swipe {x} {y} {x} {y} 900"); time.sleep(1); shot("album-selecionado")
tap("Enviar", exact=True); t0 = time.time()
while len(store) < 40 and time.time() - t0 < 60: time.sleep(.2)
say("31 fotos em %.1fs" % (time.time() - t0)); time.sleep(3); say("recebidas depois do album:", len(store)); shot("albuns-depois")
def fluidez(nome):
    tap("Álbuns", exact=True, last=True); time.sleep(3); sh(f"dumpsys gfxinfo {PKG} reset")
    tap("Fotos", exact=True, last=True); tap("Álbuns", exact=True, last=True); tap("Fotos", exact=True, last=True)
    for _ in range(8): sh(f"input swipe {W//2} {int(Hh*.75)} {W//2} {int(Hh*.25)} 200")
    out = sh(f"dumpsys gfxinfo {PKG}"); say("fluidez", nome, re.findall(r"(?:Total frames rendered|Janky frames|50th percentile|90th percentile|99th percentile): .*", out)[:5])
fluidez("nova")
shot("rolagem")
sh(f"input tap {W//2} {Hh//2}"); time.sleep(3); shot("tela-cheia"); sh("input keyevent 4"); time.sleep(1)
tap("Backup", exact=True, last=True); time.sleep(3); shot("backup")

# ---- celular que guarda (servidor de verdade, fotos chegando pela rede)
sh(f"pm clear {PKG}"); grant(); start(); tap("Guardar as fotos"); time.sleep(3); shot("casa-fotos-vazia")
tap("Casa", exact=True, last=True); wait("PIN para conectar"); shot("casa-pin")
pin = next(m for e in nodes() for m in re.findall(r"PIN (\d{6})", e.get("content-desc", "")))
adb("forward", "tcp:9765", "tcp:8765")
def call(path, data=None):
    r = urllib.request.Request("http://127.0.0.1:9765" + path, data=data, method="PUT" if data else "GET", headers={"X-Olitt-Pin": pin, "Content-Type": "image/jpeg"})
    return urllib.request.urlopen(r, timeout=30).read().decode()
say("ping real:", call("/ping"))
t0 = time.time()
for i in range(30):
    dev, alb = (("Galaxy_do_Lucas", "Camera"), ("iPhone_da_Ana", "Familia"))[i % 3 == 0]
    q = urllib.parse.urlencode({"device": dev, "album": alb, "name": f"IMG_{i:04d}.jpg"}); call("/upload?" + q, fake("srv" + str(i)))
say("30 envios ao servidor real em %.1fs" % (time.time() - t0)); say("lista real:", len(json.loads(call("/list?device=Galaxy_do_Lucas"))), len(json.loads(call("/list?device=iPhone_da_Ana"))))
tap("Fotos", exact=True, last=True); time.sleep(5); shot("casa-fotos")
sh(f"input swipe {W//2} {int(Hh*.45)} {W//2} {int(Hh*.45)} 900"); time.sleep(1); tap("Mover para a lixeira"); time.sleep(2); shot("casa-confirma-lixeira")
for t in ("Allow", "Permitir", "Move", "Mover"):
    p = find(t, True)
    if p: sh(f"input tap {p[0]} {p[1]}"); break
time.sleep(2); tap("Lixeira", exact=True, last=True); time.sleep(3); shot("casa-lixeira")
crash = adb("logcat", "-d", "-b", "crash").decode(errors="replace"); say("crash:", crash[-3000:] or "nenhum")
adb("forward", "--remove-all")
if len(sys.argv) > 2:
    # Galeria grande (milhares de fotos): mede quanto tempo a tela fica parada em cada versão.
    os.makedirs("muitas", exist_ok=True)
    for i in range(6000):
        f = f"muitas/P_{i:05d}.jpg"; open(f, "wb").write(fake(i % 300, 480, 360)); t = time.time() - i * 9000; os.utime(f, (t, t))
    sh("mkdir -p /sdcard/DCIM/Viagens"); subprocess.run(["adb", "push", "-a", "muitas/.", "/sdcard/DCIM/Viagens/"], capture_output=True, timeout=600)
    sh("content call --uri content://media --method scan_volume --arg external_primary"); time.sleep(20)
    say("fotos no celular:", sh("content query --uri content://media/external/images/media --projection _id | wc -l").strip())
    adb("root", ok=False); time.sleep(4); adb("wait-for-device")
    def cpu(pid):
        f = lambda path: sum(map(int, sh(f"cat {path}").rsplit(")", 1)[1].split()[11:13])) * 10
        return f(f"/proc/{pid}/task/{pid}/stat"), f(f"/proc/{pid}/stat")
    def travadas(nome, apk, papel):
        adb("uninstall", PKG, ok=False); adb("install", apk); grant(); store.clear(); start(); tap(papel); wait("PIN")
        tap("Endereço do servidor"); sh("input text 10.0.2.2"); tap("PIN (aparece"); sh("input text 123456"); sh("input keyevent 4"); time.sleep(1)
        tap("Conectar", exact=True, last=True); tap("Só as que eu escolher", secs=60); time.sleep(15)
        pos = {t: wait(t, exact=True, last=True, secs=60) for t in ("Fotos", "Álbuns")}
        adb("logcat", "-c"); pid = sh(f"pidof {PKG}").strip(); c0 = cpu(pid)
        for t in ("Álbuns", "Fotos") * 3:
            sh("input tap %d %d" % pos[t]); time.sleep(4)
        c1 = cpu(pid)
        for _ in range(8): sh(f"input swipe {W//2} {int(Hh*.75)} {W//2} {int(Hh*.25)} 200")
        c2 = cpu(pid); time.sleep(30); c3 = cpu(pid)
        say("CPU", nome, "| ms na tela/no app todo: trocar de aba 6x", [b - a for a, b in zip(c0, c1)], "rolar 8x", [b - a for a, b in zip(c1, c2)], "parado 30s", [b - a for a, b in zip(c2, c3)])
        # inclui as atualizacoes em segundo plano
        l = adb("logcat", "-d").decode(errors="replace")
        sk = [int(m) for a, m in re.findall(r"^\S+ \S+\s+(\d+).*Skipped (\d+) frames", l, re.M) if a == pid]
        dv = [int(m) for m in re.findall(r"Davey! duration=(\d+)ms", l)]
        say("TRAVADAS", nome, "| quadros pulados:", sk, "| paradas (ms):", dv)
    travadas("nova", sys.argv[1], "Enviar as fotos")
    travadas("teste 3", sys.argv[2], "Meu celular do dia a dia")
say("FIM OK")
