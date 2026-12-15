"""Uji update dan fitur utama di emulator. Dijalankan oleh uji-update.yml.

Kandidat.apk ada: ditimpakan lewat adb. Tidak ada: update lewat tombol di aplikasi."""
import atexit, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

PAKET = "id.bukukerja.app"
# Letak tombol keyboard bawaan emulator pixel_6 (1080x2400)
KEYBOARD_HURUF = [(540, 1870), (324, 1870), (756, 1870)]
KEYBOARD_ENTER = (1000, 2190)
os.makedirs("layar", exist_ok=True)
urut = 0


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True, timeout=90).stdout


def sh(p):
    return adb("shell", p).decode("utf-8", "replace")


def simpan_log():
    with open("layar/logcat.txt", "wb") as f:
        f.write(adb("logcat", "-d", "-b", "main,system,crash,events,kernel"))


adb("logcat", "-G", "16M")
atexit.register(simpan_log)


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
    print("--- CRASH\n" + adb("logcat", "-d", "-b", "crash").decode("utf-8", "replace")[-4000:])
    print("--- LOG\n" + adb("logcat", "-d", "-s", "BukuKerja", "chromium", "ActivityTaskManager:I").decode("utf-8", "replace")[-5000:])
    sys.exit(f"GAGAL: tidak menemukan {pola!r}")


def ketuk(n):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    sh(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(1.5)


def versi():
    return re.search(r"versionName=(\S+)", sh(f"dumpsys package {PAKET}")).group(1)


def buka():
    print("buka:", " ".join(sh(f"am start -W -n {PAKET}/.MainActivity").split()))
    time.sleep(4)


def kembali_ke_daftar():
    if "mInputShown=true" in sh("dumpsys input_method"):
        sh("input keyevent BACK")
        time.sleep(1.5)
    sh("input keyevent BACK")
    tunggu(r"^(\+ Bab|Tambah bab)$")


def kotak_isi():
    """Kotak ketik catatan = EditText terakhir (yang pertama bisa nama bab)."""
    for _ in range(20):
        k = [n for n in simpul() if "EditText" in n.get("class", "")]
        if k:
            return k[-1]
        time.sleep(1)
    tunggu("kotak isi catatan", 1)


def keyboard():
    return "mInputShown=true" in sh("dumpsys input_method")


def ketuk2(x, y):
    """Ketuk 2x dengan jeda seperti jari; perintah input lambat dimulai, jadi dijalankan berbarengan."""
    sh(f"input tap {x} {y} & sleep 0.18; input tap {x} {y}; wait")
    time.sleep(2)


def batas(n):
    return tuple(map(int, re.findall(r"\d+", n.get("bounds"))))


def gagal(teks):
    foto("GAGAL")
    sys.exit("GAGAL: " + teks)


def harus_ada(teks):
    isi = ""
    for _ in range(6):
        isi = kotak_isi().get("text")
        if teks in isi:
            return isi
        time.sleep(1)
    gagal(f"{teks!r} tidak ada di {isi!r}")


def mulai_edit():
    x1, y1, x2, y2 = batas(kotak_isi())
    for _ in range(4):
        ketuk2((x1 + x2) // 2, min(y2 - 40, y1 + 900))
        if keyboard():
            return
    gagal("keyboard tidak muncul setelah ketuk 2x")


def update_lewat_aplikasi(lama):
    ketuk(tunggu("^Update tersedia$"))
    ketuk(tunggu("^Perbarui$"))
    tunggu(r"(?i)allow from this source")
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
            return
        time.sleep(1)
    foto("GAGAL")
    sys.exit("GAGAL: versi tidak berubah")



def hidup(langkah):
    if not sh(f"pidof {PAKET}").strip():
        print(adb("logcat", "-d", "-b", "crash").decode("utf-8", "replace")[-5000:])
        gagal("aplikasi mati: " + langkah)
    print("OK", langkah)


sh("settings put global hide_error_dialogs 1")  # "Pixel Launcher isn't responding" menutupi layar
sh("am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS")


def gms():
    return sh("pidof com.google.android.gms.persistent").strip()


# Layanan Google memulai ulang dirinya setelah emulator menyala dan ikut menutup aplikasi lain: tunggu 60 detik tanpa perubahan
akhir, lama_pid, sejak = time.time() + 300, "", time.time()
while time.time() < akhir and time.time() - sejak < 60:
    pid = gms()
    if not pid or pid != lama_pid:
        lama_pid, sejak = pid, time.time()
    time.sleep(3)
print("layanan Google tenang", lama_pid)
print(adb("install", "BukuKerja.apk").decode())
buka()
time.sleep(5)
if cari(r"^Nanti$") is not None:
    ketuk(tunggu(r"^Nanti$"))
ketuk(tunggu("^Tambah bab$"))
sh("input text RapatUji")
ketuk(tunggu("^Tambah$"))
tunggu("RapatUji")
sh(f"am force-stop {PAKET}")
print(adb("install", "-r", "Kandidat.apk").decode())
buka()
tunggu("RapatUji")
hidup("terbuka setelah update, catatan tetap ada")
foto("daftar-isi")
ketuk(tunggu("^Pesan masuk"))
tunggu("Masukkan kode kotak pesan")
sh("input text UJAPRATAMAKQTAK2")
sh("input keyevent ENTER")
for _ in range(20):
    n = cari("(?i)^Allow$")
    if n is not None:
        foto("izin-notifikasi")
        ketuk(n)
        break
    time.sleep(1)
tunggu("Laporan penjualan")
hidup("pesan terambil")
foto("pesan-masuk")
time.sleep(10)
print(adb("logcat", "-d", "-s", "BukuKerja").decode("utf-8", "replace")[-1500:])


def popup():
    """Letak pop-up di layar, atau None."""
    t = sh("dumpsys window windows")
    for b in t.split("Window #")[1:]:
        if "PopupPesan}" in b.split("\n")[0]:
            m = re.search(r" frame=\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]", b)
            if m:
                return tuple(map(int, m.groups()))
    return None


def tunggu_sampai(cek, nama):
    for _ in range(80):
        h = cek()
        if h:
            print("OK", nama)
            return h
        time.sleep(2)
    print(adb("logcat", "-d", "-s", "BukuKerja").decode("utf-8", "replace")[-1500:])
    gagal(nama)


# 1. Tanpa izin: tombol Aktifkan terlihat, notifikasi biasa, ketukannya membuka pesan
tunggu("^Aktifkan$")
sh("input keyevent HOME")
tunggu_sampai(lambda: "UjiNotif" in sh("dumpsys notification --noredact | grep -a UjiNotif"), "notifikasi datang tanpa izin pop-up")
if popup():
    gagal("pop-up muncul tanpa izin")
sh(f"am kill {PAKET}")
sh("cmd statusbar expand-notifications")
time.sleep(2)
foto("notifikasi")
ketuk(tunggu("UjiNotif"))
tunggu("^Hapus pesan$")
hidup("notifikasi membuka pesannya")

# 2. Dengan izin: pop-up di atas aplikasi lain saat aplikasi mati
sh(f"appops set {PAKET} SYSTEM_ALERT_WINDOW allow")
sh("input keyevent HOME")
time.sleep(2)
sh(f"am kill {PAKET}")
sh("am start -a android.settings.SETTINGS")
x1, y1, x2, y2 = tunggu_sampai(popup, "pop-up muncul di atas aplikasi lain")
time.sleep(1)
foto("popup")
d = int(re.search(r"(\d+)\s*$", sh("wm density")).group(1)) / 160
sh(f"input tap {int(x2 - 56 * d)} {int(y2 - 32 * d)}")
time.sleep(5)
foto("setelah-buka")
tunggu("^Hapus pesan$")
hidup("tombol Buka membuka pesannya")
