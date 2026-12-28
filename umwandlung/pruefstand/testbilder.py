"""Rendert Aufnahmen der Beispielwohnung (eigene Inhalte, keine fremden Fotos) für den Test der Umwandlung.
Aufruf: python3 testbilder.py ZIELORDNER [ANZAHL]"""
import base64, functools, http.server, math, pathlib, sys, threading
from playwright.sync_api import sync_playwright
W = pathlib.Path(__file__).resolve().parents[2] / "app/src/main/assets/viewer"; Z = pathlib.Path(sys.argv[1]); Z.mkdir(parents=True, exist_ok=True); N = int(sys.argv[2]) if len(sys.argv) > 2 else 20
class Still(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass
S = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Still, directory=str(W))); threading.Thread(target=S.serve_forever, daemon=True).start()
with sync_playwright() as p:
    b = p.chromium.launch(args=["--use-angle=swiftshader", "--enable-unsafe-swiftshader"]); s = b.new_page(viewport={"width": 1280, "height": 720}); s.goto(f"http://127.0.0.1:{S.server_port}/index.html"); s.wait_for_selector("#laden", state="detached", timeout=120000)
    for i in range(N):
        t = i / N * 2 * math.pi  # einmal im Kreis drehen und dabei ein Stück gehen
        x, z = 3.45 + 0.75 * math.cos(t), 2.75 + 0.45 * math.sin(t); w = -t - 0.6
        d = s.evaluate("([x,z,w])=>{const p=__pruef,k=p.kamera,r=p.renderer;r.setAnimationLoop(null);k.fov=62;k.position.set(x,1.5,z);k.rotation.set(-.14,w,0,'YXZ');k.updateProjectionMatrix();k.updateMatrixWorld();r.render(p.szene,k);return r.domElement.toDataURL('image/jpeg',.86)}", [x, z, w])
        (Z / f"{i:02d}.jpg").write_bytes(base64.b64decode(d.split(",")[1]))
    b.close()
