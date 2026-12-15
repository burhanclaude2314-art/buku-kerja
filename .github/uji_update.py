"""Uji alur update di emulator. Dijalankan oleh uji-update.yml."""
import os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PAKET = "id.bukukerja.app"
os.makedirs("layar", exist_ok=True)
urut = 0


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True, timeout=90).stdout


def sh(p):
    return adb("shell", p).decode("utf-8", "replace")


def foto(nama):
    global urut
    urut += 1
    with open(f"layar/{urut:02d}-{nama}.png", "wb") as f:
        f.write(adb("exec-out", "screencap", "-p"))


def simpul():
    sh("uiautomator dump /sdcard/u.xml")
    t = sh("cat /sdcard/u.xml")
    try:
        return list(ET.fromstring(t[t.index("<?xml"):]).iter("node"))
    except (ValueError, ET.ParseError):
        return []


def cari(pola, kelas=None):
    for n in simpul():
        teks = n.get("text") or n.get("content-desc") or ""
        if re.search(pola, teks) and (not kelas or kelas in n.get("class", "")):
            return n
    return None


def tunggu(pola, detik=40, kelas=None):
    akhir = time.time() + detik
    while time.time() < akhir:
        n = cari(pola, kelas)
        if n is not None:
            return n
        time.sleep(1)
    foto("GAGAL")
    print([(n.get("class"), n.get("text"), n.get("content-desc")) for n in simpul() if n.get("text") or n.get("content-desc")])
    print(adb("logcat", "-d", "-s", "BukuKerja", "AndroidRuntime", "chromium").decode("utf-8", "replace")[-6000:])
    sys.exit(f"GAGAL: tidak menemukan {pola!r}")


def ketuk(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(1.5)


def versi():
    return re.search(r"versionName=(\S+)", sh(f"dumpsys package {PAKET}")).group(1)


def buka():
    sh(f"am start -W -n {PAKET}/.MainActivity")
    time.sleep(4)


print(adb("install", "BukuKerja.apk").decode())
lama = versi()
print("terpasang", lama)
buka()
tunggu(r"Versi .* tersedia")
foto("pemberitahuan")
ketuk(tunggu(r"^Nanti$"))
ketuk(tunggu(r"^\+ Bab$"))
sh("input text RapatUji")
ketuk(tunggu(r"^Tambah$"))
foto("daftar-isi")
ketuk(tunggu("RapatUji"))
ketuk(tunggu("", kelas="EditText"))
sh("input text CatatanPenting123")
time.sleep(2)
foto("mengetik")
if "mInputShown=true" in sh("dumpsys input_method"):
    sh("input keyevent BACK")
    time.sleep(1)
sh("input keyevent BACK")
tunggu("Daftar Isi")
print("OK tombol kembali ke daftar isi")
ketuk(tunggu("^Update tersedia$"))
ketuk(tunggu("^Perbarui$"))
izin = tunggu(r"(?i)allow from this source|install unknown apps")
foto("izin")
ketuk(tunggu(r"(?i)allow from this source"))
sh("input keyevent BACK")
time.sleep(3)
if PAKET not in sh("dumpsys activity activities | grep -m1 -i topResumedActivity") and cari(r"^(Update|Install)$") is None:
    print("aplikasi ditutup Android setelah izin diberikan; buka lagi")
    buka()
    if cari("^Perbarui$") is None:
        ketuk(tunggu("^Update tersedia$"))
    ketuk(tunggu("^Perbarui$"))
tombol = tunggu(r"^(Update|UPDATE|Install|INSTALL)$", 90)
foto("layar-pasang")
ketuk(tombol)
for _ in range(60):
    if versi() != lama:
        break
    time.sleep(1)
else:
    foto("GAGAL")
    sys.exit("GAGAL: versi tidak berubah")
print("OK update", lama, "->", versi())
time.sleep(3)
buka()
ketuk(tunggu("RapatUji"))
tunggu("CatatanPenting123")
foto("setelah-update")
print("OK catatan masih ada setelah update")
