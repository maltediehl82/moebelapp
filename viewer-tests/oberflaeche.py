"""Bedienprobe der Raumansicht in einem Handy-großen Browserfenster.
Aufruf: python3 viewer-tests/oberflaeche.py [Bildordner]   (braucht playwright)"""
import base64, functools, http.server, json, pathlib, struct, sys, threading
from playwright.sync_api import sync_playwright

WURZEL = pathlib.Path(__file__).resolve().parents[1] / "app/src/main/assets/viewer"
ZIEL = pathlib.Path(sys.argv[1]) if len(sys.argv) > 1 else None

class Still(http.server.SimpleHTTPRequestHandler):
    def log_message(self, *a): pass

srv = http.server.ThreadingHTTPServer(("127.0.0.1", 0), functools.partial(Still, directory=str(WURZEL)))
threading.Thread(target=srv.serve_forever, daemon=True).start()
fehler = []
with sync_playwright() as p:
    b = p.chromium.launch(args=["--use-gl=angle", "--use-angle=swiftshader", "--enable-unsafe-swiftshader"])
    s = b.new_page(viewport={"width": 412, "height": 892}, device_scale_factor=1)
    s.on("pageerror", lambda e: fehler.append(str(e)))
    s.on("console", lambda m: m.type == "error" and fehler.append(m.text))
    s.goto(f"http://127.0.0.1:{srv.server_port}/index.html")
    s.wait_for_selector("#laden", state="detached", timeout=120000)
    foto = lambda n: ZIEL and (s.wait_for_timeout(700), s.screenshot(path=str(ZIEL / f"{n}.png"), timeout=120000))
    lage = lambda i: s.evaluate("i=>{const t=__pruef.teile.get(i);return [t.x,t.y,t.z,t.w]}", i)
    punkt = lambda i, h=.5: s.evaluate("""([i,h])=>{const {teile,kamera}=__pruef,t=teile.get(i),v=t.g.position.clone();v.y+=t.h*h;v.project(kamera);
        return [(v.x+1)/2*innerWidth,(1-v.y)/2*innerHeight]}""", [i, h])
    def zug(a, dx, dy):
        s.mouse.move(*a); s.mouse.down(); s.mouse.move(a[0] + dx / 2, a[1] + dy / 2, steps=3); s.mouse.move(a[0] + dx, a[1] + dy, steps=4); s.mouse.up()
    foto("1-start")
    stoesse = s.evaluate("()=>{const p=__pruef;return [...p.teile.values()].filter(t=>t.halt!=='wand'&&!p.frei(t,t.x,t.z)).map(t=>t.id)}")
    assert not stoesse, f"Beispielraum hat Überschneidungen: {stoesse}"

    s.click("#oben"); s.wait_for_timeout(600); foto("2-oben")
    c0, v0 = lage("couchtisch"), lage("vase")
    ecke = s.evaluate("""()=>{const {teile,kamera}=__pruef,t=teile.get('couchtisch'),v=t.g.position.clone();v.x+=.42;v.y=.4;v.project(kamera);return [(v.x+1)/2*innerWidth,(1-v.y)/2*innerHeight]}""")
    zug(ecke, 0, -40); c1, v1 = lage("couchtisch"), lage("vase")
    assert c1[0] > c0[0] + .1, "Couchtisch ließ sich nicht ziehen"
    assert abs((v1[0] - v0[0]) - (c1[0] - c0[0])) < 1e-3, "Vase kam nicht mit"
    s.click("#links"); assert abs(lage("couchtisch")[3] - 0.2618) < .001, "Drehen"; foto("3-gewaehlt")
    s.click("#rueckgaengig"); s.click("#rueckgaengig"); s.wait_for_timeout(100)
    assert all(abs(x - y) < 1e-3 for x, y in zip(lage("couchtisch"), c0)), "Rückgängig"
    s.click("#wzu")
    zug(punkt("sofa"), 400, 0); assert lage("sofa")[2] < 5.6 - .47, "Sofa ging durch die Wand"
    s.click("#rueckgaengig"); s.click("#wzu")

    # Eigene Maße: Couchtisch wird höher, die Vase steigt mit; unmögliche Höhe wird abgelehnt; Rückgängig stellt alles her
    s.evaluate("()=>__pruef.waehle(__pruef.teile.get('couchtisch'))"); v0 = lage("vase"); s.click("#massauf"); s.fill("#mh", "abc"); assert s.is_disabled("#mok")
    s.fill("#mh", "55"); s.fill("#mb", "120,5"); foto("4-masse"); s.click("#mok")
    maß = lambda i: s.evaluate("i=>{const t=__pruef.teile.get(i);return [t.b,t.h,t.t]}", i)
    assert maß("couchtisch") == [1.205, .55, .6] and abs(lage("vase")[1] - v0[1] - .15) < 1e-6, "Eigene Maße"
    s.click("#massauf"); s.fill("#mh", "400"); s.click("#mok"); assert maß("couchtisch")[1] == .55, "Höher als der Raum"
    s.reload(); s.wait_for_selector("#laden", state="detached", timeout=120000); assert maß("couchtisch") == [1.205, .55, .6], "Maße nicht gespeichert"
    s.evaluate("()=>__pruef.waehle(__pruef.teile.get('couchtisch'))"); s.click("#massauf"); s.click("#mzurueck"); assert maß("couchtisch") == [1.1, .4, .6]
    s.click("#rueckgaengig"); s.wait_for_timeout(100); assert maß("couchtisch")[0] == 1.205; s.click("#wzu")
    # Tür öffnen und schließen
    s.evaluate("()=>{const p=__pruef;p.ort.x=3.4;p.ort.z=3.6;p.blick.w=Math.PI;p.blick.n=0;p.zeichne()}"); s.wait_for_timeout(500)
    s.mouse.click(250, 380); s.wait_for_timeout(400); assert s.evaluate("()=>JSON.parse(__pruef.stand()).tueren[0]"), "Tür ging nicht auf"; foto("4-tuer")
    # Entferntes lässt sich in beliebiger Reihenfolge zurückholen, auch nach Neustart
    for i in ("sessel", "lowboard", "tv", "bild1"): s.evaluate("i=>__pruef.waehle(__pruef.teile.get(i))", i); s.click("#weg")
    s.reload(); s.wait_for_selector("#laden", state="detached", timeout=120000)
    alt = lage("sessel"); hol = lambda n: (s.click("#neu"), s.click(f"#liste button:has(.zurueck):has-text('{n}')"), s.wait_for_timeout(150))
    s.click("#neu"); assert s.locator("#liste .zurueck").count() == 4, "Liste der entfernten Gegenstände"; foto("4-entfernt"); s.click("#lzu")
    hol("Sessel"); assert lage("sessel") == alt, "Sessel nicht am alten Platz"; s.click("#wzu")
    hol("Fernseher"); assert lage("tv")[1] == 0, "Fernseher schwebt ohne Lowboard"; s.click("#wzu")
    hol("Lowboard"); assert s.evaluate("()=>{const p=__pruef,t=p.teile.get('lowboard');return p.frei(t,t.x,t.z)}"), "Lowboard steckt in etwas"; s.click("#wzu")
    hol("Wandbild"); s.click("#wzu"); s.click("#neu"); assert s.locator("#liste .zurueck").count() == 0; s.click("#lzu")
    for w, h in ((360, 640), (780, 330), (412, 892)):
        s.set_viewport_size({"width": w, "height": h}); s.click("#neu"); r = s.locator("#lager").bounding_box(); l = s.locator("#liste").bounding_box()
        assert r["x"] >= 0 and r["y"] >= 0 and r["x"] + r["width"] <= w + 1 and r["y"] + r["height"] <= h + 1 and l["height"] > 200, f"Menü nicht ganz sichtbar bei {w}x{h}: {r}"
        s.locator("#liste button").last.scroll_into_view_if_needed(); b2 = s.locator("#liste button").last.bounding_box(); assert b2["y"] + b2["height"] <= h, "Letzter Eintrag unerreichbar"
        if w == 780: foto("4-quer")
        s.click("#lzu")
    s.click("#oben")
    s.click("#neu"); foto("4-lager"); s.click("text=Kleiderschrank"); s.wait_for_timeout(400)
    neu = s.evaluate("()=>{const p=__pruef,t=[...p.teile.values()].find(t=>t.extra);return p.frei(t,t.x,t.z)}"); assert neu, "Neuer Schrank steht im Weg"
    s.click("#wzu"); s.click("#oben"); s.click("#abend"); s.wait_for_timeout(400)
    s.evaluate("()=>{for(const i of ['stehlampe','haengelampe','tv'])__pruef.schalte(__pruef.teile.get(i),true)}"); foto("5-abend")
    s.evaluate("()=>__pruef.waehle(__pruef.teile.get('tv'))"); s.click("#schalten"); assert s.inner_text("#schalten") == "Einschalten"
    s.reload(); s.wait_for_selector("#laden", state="detached", timeout=120000)
    assert s.evaluate("()=>[...__pruef.teile.values()].some(t=>t.extra)&&__pruef.teile.get('stehlampe').an"), "Anordnung nicht wiederhergestellt"

    # Rekonstruierter Raum: fünfeckiger, schiefer Grundriss mit einem GLB-Modell, dazu ein Möbel aus einem Foto
    def glb():
        P = [(x, y, z) for x in (-3, 5) for y in (1, 2) for z in (0, 9)]
        I = [0,1,3,0,3,2, 4,6,7,4,7,5, 0,4,5,0,5,1, 2,3,7,2,7,6, 0,2,6,0,6,4, 1,5,7,1,7,3]
        d = b"".join(struct.pack("<3f", *q) for q in P) + struct.pack("<36H", *I)
        j = json.dumps({"asset": {"version": "2.0"}, "scene": 0, "scenes": [{"nodes": [0]}], "nodes": [{"mesh": 0}],
            "meshes": [{"primitives": [{"attributes": {"POSITION": 0}, "indices": 1}]}], "buffers": [{"byteLength": len(d)}],
            "bufferViews": [{"buffer": 0, "byteLength": 96}, {"buffer": 0, "byteOffset": 96, "byteLength": 72}],
            "accessors": [{"bufferView": 0, "componentType": 5126, "count": 8, "type": "VEC3", "min": [-3, 1, 0], "max": [5, 2, 9]},
                          {"bufferView": 1, "componentType": 5123, "count": 36, "type": "SCALAR"}]}).encode()
        j += b" " * (-len(j) % 4)
        return struct.pack("<4sII", b"glTF", 2, 28 + len(j) + len(d)) + struct.pack("<I4s", len(j), b"JSON") + j + struct.pack("<I4s", len(d), b"BIN\0") + d
    raum = {"version": 1, "name": "Probe", "raum": {"umriss": [[0, 0], [0.6, 4], [3, 5.2], [5, 3.6], [4.4, 0]], "hoehe": 2.4}, "start": {"x": 3, "z": 4, "blick": [2, 1, 0]},
            "gegenstaende": [{"id": "g", "name": "Truhe", "modell": "truhe.glb", "masse": [1.2, 0.5, 0.6], "position": [2, 0, 1.5], "drehung": 30, "ablage": True, "funktion": "licht"}]}
    s.route("**/probe/szene.json", lambda r: r.fulfill(json=raum)); s.route("**/probe/truhe.glb", lambda r: r.fulfill(body=glb()))
    foto_url = "data:image/svg+xml;base64," + base64.b64encode(b'<svg xmlns="http://www.w3.org/2000/svg" width="300" height="400"><rect width="300" height="400" fill="#275"/><circle cx="150" cy="200" r="90" fill="#fc3"/></svg>').decode()
    s.add_init_script("window.gesichert=[];window.MoebelApp={start:()=>JSON.stringify(%s),speichern:j=>gesichert.push(j),zurueck(){window.raus=1}}" % json.dumps(
        {"szene": "probe/szene.json", "name": "Probe", "anordnung": None, "moebel": [{"name": "Neuer Schrank", "masse": [0.9, 1.2, 0.4], "bild": foto_url, "farbe": "#225544"}]}))
    s.reload(); s.wait_for_selector("#laden", state="detached", timeout=120000)
    g = s.evaluate("()=>{const t=__pruef.teile.get('g'),b=new (t.g.position.constructor)();t.g.rotation.y=0;t.g.updateMatrixWorld(true);let lo=[9,9,9],hi=[-9,-9,-9];t.g.traverse(o=>{const p=o.geometry?.attributes.position;if(!p||o.userData.teil!=='g')return;for(let i=0;i<p.count;i++){b.fromBufferAttribute(p,i).applyMatrix4(o.matrixWorld);b.toArray().forEach((v,k)=>{lo[k]=Math.min(lo[k],v);hi[k]=Math.max(hi[k],v)})}});t.g.rotation.y=t.w;return [hi[0]-lo[0],hi[1]-lo[1],hi[2]-lo[2],lo[1]]}")
    assert all(abs(x - y) < 1e-3 for x, y in zip(g, [1.2, .5, .6, 0])), f"GLB nicht auf Maß gebracht: {g}"
    s.click("#neu"); s.click("text=Neuer Schrank"); s.wait_for_timeout(400); assert s.evaluate("()=>gesichert.length>0"), "App bekam keine Anordnung"
    s.click("#wzu"); foto("6-foto"); s.click("#zurueck"); assert s.evaluate("()=>window.raus===1")

    # Aufmaß: Raum in beliebigen Einheiten (hier 1,7-fach), der Maßstab ist noch offen
    demo = json.loads((WURZEL / "demo/szene.json").read_text()); K = 1.7
    demo["massstab"] = "offen"; r = demo["raum"]; r["umriss"] = [[x * K, z * K] for x, z in r["umriss"]]; r["hoehe"] *= K
    for o in r["oeffnungen"]:
        for k in ("von", "breite", "unten", "hoehe"): o[k] *= K
    for g in demo["gegenstaende"]: g["masse"] = [v * K for v in g["masse"]]; g["position"] = [v * K for v in g["position"]]
    s.close(); s = b.new_page(viewport={"width": 412, "height": 892}); s.on("pageerror", lambda e: fehler.append(str(e)))
    s.route("**/offen/szene.json", lambda q: q.fulfill(json=demo))
    s.add_init_script("""window.MoebelApp={start:()=>JSON.stringify({szene:'offen/szene.json',name:'Umgewandelt',einfuegen:null,anordnung:JSON.parse(sessionStorage.a||'null'),
        moebel:[{id:'m1',name:'Neuer Schrank',masse:[0.9,1.2,0.4],bild:%s,farbe:'#225544'}]}),speichern:j=>{sessionStorage.a=j},zurueck(){},neuesMoebel(){window.bild=1}}""" % json.dumps(foto_url))
    da = lambda: s.wait_for_selector("#laden", state="detached", timeout=120000)
    s.goto(f"http://127.0.0.1:{srv.server_port}/index.html"); da(); s.wait_for_timeout(500)
    hoehe = lambda: s.evaluate("()=>__pruef.def().raum.hoehe")
    assert s.is_visible("#aufmass"), "Aufmaß wurde nicht angeboten"; assert abs(hoehe() - 2.6) < .13, f"Schätzung daneben: {hoehe()}"
    foto("7-aufmass")
    s.click("#azu"); s.click("#neu"); assert s.is_visible("#aufmass") and not s.is_visible("#lager"), "Möbel ohne Maßstab möglich"
    g = s.locator('[data-ende="1"]').bounding_box(); x, y = g["x"] + 28, g["y"] + 28; vorher = s.inner_text("#afolge")
    s.mouse.move(x + 5, y + 5); s.mouse.down(); s.mouse.move(x + 5, y - 40, steps=4); s.mouse.up(); s.wait_for_timeout(300)
    assert s.inner_text("#afolge") != vorher, "Ende der Latte ließ sich nicht ziehen"; foto("8-gezogen")
    s.click("#aandere"); s.wait_for_timeout(200); assert s.input_value("#alaenge") == "0,8", "Türbreite nicht angeboten"; s.click("#aandere"); s.fill("#alaenge", "abc"); assert s.is_disabled("#aok")
    alt = hoehe(); s.fill("#alaenge", "1,1"); s.click("#aok"); s.wait_for_timeout(300); da()
    assert abs(hoehe() / alt - 1.1) < .002, "Aufmaß nicht übernommen"; assert not s.is_visible("#aufmass")
    assert abs(s.evaluate("()=>{const t=__pruef.teile.get('sofa');return t.g.position.x/t.x}") - 1) < 1e-6
    s.click("#neu"); s.click("text=Neuer Schrank"); s.wait_for_timeout(400)
    s.click("#wzu"); s.click("#massstab"); s.fill("#alaenge", "0,9"); s.click("#aok"); s.wait_for_timeout(300); da()
    t = s.evaluate("()=>{const p=__pruef,t=[...p.teile.values()].find(t=>t.extra);return [t.b,t.h,t.t,p.frei(t,t.x,t.z)]}")
    assert t == [0.9, 1.2, 0.4, True], f"Eigenes Möbel verändert: {t}"
    s.click("#neu"); s.click("text=Neues Möbel aus einem Bild"); assert s.evaluate("()=>window.bild===1")

    # Fehlende Wand: Meldung, zurechtziehen, bestätigen, teilen, Maße eintragen, Rückgängig, Neuladen
    leer = {"version": 1, "name": "Lücke", "massstab": "offen", "massstabGrund": ["Raumhöhe"], "raum": {"umriss": [[0, 0], [5, 0], [5, 4], [0, 4]], "hoehe": 2.5,
            "wandbilder": [{"wand": 0, "datei": foto_url}]}, "start": {"x": 2.5, "z": 2, "blick": [2.5, 1.2, 0]},
            "hinweise": [{"art": "wand", "wand": 1, "von": 1, "bis": 3}, {"art": "wand", "wand": 2, "von": 0, "bis": 1.5}, {"art": "bilder", "anzahl": 2}],
            "gegenstaende": [{"id": "bild", "name": "Wandbild", "bauart": "bild", "halt": "wand", "masse": [0.6, 0.4, 0.02], "position": [4.988, 1.4, 2], "drehung": -90, "optionen": {}},
                             {"id": "stuhl", "name": "Stuhl", "bauart": "stuhl", "masse": [0.45, 0.8, 0.5], "position": [4.5, 0, 3.4]}]}
    s.close(); s = b.new_page(viewport={"width": 412, "height": 892}); s.on("pageerror", lambda e: fehler.append(str(e))); s.on("console", lambda m: m.type == "error" and fehler.append(m.text))
    s.route("**/luecke/szene.json", lambda q: q.fulfill(json=leer))
    s.add_init_script("window.MoebelApp={start:()=>JSON.stringify({szene:'luecke/szene.json',name:'Lücke',einfuegen:null,anordnung:JSON.parse(sessionStorage.a||'null'),moebel:[]}),speichern:j=>{sessionStorage.a=j},zurueck(){window.raus=1},neuesMoebel(){}}")
    s.goto(f"http://127.0.0.1:{srv.server_port}/index.html"); da(); s.wait_for_timeout(500)
    assert s.is_visible("#meldung") and "2 Stellen" in s.inner_text("#mtext") and "3,5 m" in s.inner_text("#mtext"), s.inner_text("#mtext"); foto("9-meldung")
    umriss = lambda: s.evaluate("()=>__pruef.def().raum.umriss.map(p=>p.map(v=>+v.toFixed(3)))"); luecken = lambda: s.evaluate("()=>__pruef.def().raum.luecken.map(l=>l.wand)")
    stelle = lambda x, z: s.evaluate("""([x,z])=>{const {kamera}=__pruef,v=kamera.position.clone().set(x,2.5,z).project(kamera);return [(v.x+1)/2*innerWidth,(1-v.y)/2*innerHeight]}""", [x, z])
    s.click("#mwaende"); s.wait_for_timeout(700); assert s.is_visible("#wastimmt"); foto("10-waende")
    a, z = stelle(5, 2), stelle(5.6, 2); zug(a, z[0] - a[0], z[1] - a[1]); s.wait_for_timeout(300)
    u = umriss(); assert abs(u[1][0] - 5.6) < .08 and u[1][0] == u[2][0] and u[0] == [0, 0], u; assert luecken() == [2], luecken()
    assert abs(lage("bild")[0] - u[1][0] + .012) < .01, "Wandbild blieb zurück"
    a = stelle(2, 4); s.mouse.click(*a); s.click("#wastimmt"); assert luecken() == []
    a = stelle(0, 2); s.mouse.click(*a); s.click("#wateilen"); assert len(umriss()) == 5
    a, z = stelle(0, 3), stelle(-.7, 3); zug(a, z[0] - a[0], z[1] - a[1]); assert len(umriss()) == 6, umriss(); foto("11-nische")
    s.click("#rueckgaengig"); s.wait_for_timeout(300); assert len(umriss()) == 5
    a = stelle(2, 0); s.mouse.click(*a); s.fill("#walaenge", "480"); s.fill("#wahoehe", "262,5"); s.click("#waok"); s.wait_for_timeout(200)
    assert umriss()[1] == [4.8, 0] and hoehe() == 2.625, (umriss(), hoehe()); assert s.evaluate("()=>{const p=__pruef,t=p.teile.get('stuhl');return p.frei(t,t.x,t.z)}"), "Stuhl steht außerhalb"
    s.click("#wazu"); s.wait_for_timeout(200); assert s.is_visible("#aufmass"), "Nach den Wänden folgt der Maßstab"; fertigU = umriss(); s.fill("#alaenge", "2"); s.click("#aok"); s.wait_for_timeout(300); da()
    assert abs(umriss()[1][0] - 9.6) < .01 and not s.is_visible("#meldung"), umriss(); foto("12-danach")
    b.close()
fehler = [f for f in fehler if "GPU" not in f and "favicon" not in f]
assert not fehler, fehler
print("Bedienprobe bestanden")
