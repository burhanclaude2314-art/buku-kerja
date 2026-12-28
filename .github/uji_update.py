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
sh("settings put global hide_error_dialogs 1")  # "Pixel Launcher isn't responding" menutupi aplikasi di emulator lambat
atexit.register(simpan_log)


def cetak_foto():
    import base64, glob
    for f in sorted(glob.glob("layar/*.png")):
        b = base64.b64encode(open(f, "rb").read()).decode()
        for k in range(0, len(b), 4000):
            print("FOTO", os.path.basename(f), b[k:k + 4000])


atexit.register(cetak_foto)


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


kandidat = os.path.exists("Kandidat.apk")
if kandidat:
    # Pop-up Catatan dari widget: judul berjajar menyamping. Tidak diekspor, jadi dibuka sebagai root
    print(adb("install", "Kandidat.apk").decode())
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    sh(f"am start -W -n {PAKET}/.PopupReferensi --es jenis catatan")
    tunggu("^Catatan$")
    foto("popup-catatan-awal")
    JUDUL = ["Belanja", "SupplierMakanan", "IdeKontenVideo", "JadwalKirim"]
    for j in JUDUL:
        ketuk(tunggu(r"^\+$"))
        sh(f"input text {j}")
        ketuk(tunggu("^Simpan$"))
        tunggu(f"^{j}$")
        sh(f"input text Isi{j}")
    foto("popup-catatan-menulis")
    if cari("^Catatan$") is not None:
        gagal("deretan judul tidak bergeser ke judul yang dibuka")
    kiri, kanan = batas(tunggu("^IdeKontenVideo$")), batas(tunggu("^JadwalKirim$"))
    if kiri[1] != kanan[1] or kiri[2] > kanan[0]:
        gagal(f"judul tidak berjajar menyamping: {kiri} {kanan}")
    ketuk(tunggu("^IdeKontenVideo$"))  # pindah saat menulis: tulisan tersimpan
    tunggu("^IsiIdeKontenVideo$")
    foto("popup-catatan-pindah")
    ketuk(tunggu("^JadwalKirim$"))
    tunggu("^IsiJadwalKirim$")
    print("OK pindah judul saat menulis, tulisan tersimpan")
    y = (batas(tunggu("^JadwalKirim$"))[1] + batas(tunggu("^JadwalKirim$"))[3]) // 2
    for _ in range(3):
        sh(f"input swipe 300 {y} 800 {y} 300")
        time.sleep(1)
    tunggu("^Catatan$", 5)
    tunggu("^IsiJadwalKirim$", 5)  # menggeser judul tidak mengganti catatan
    foto("popup-catatan-digeser")
    print("OK deretan judul bisa digeser")
    x1, y1, x2, y2 = batas(tunggu("^Belanja$"))
    sh(f"input swipe {(x1 + x2) // 2} {y} {(x1 + x2) // 2} {y} 900")
    tunggu("^Ganti judul$")
    foto("popup-catatan-menu")
    ketuk(tunggu("^Hapus$"))
    ketuk(tunggu("(?i)^hapus$"))
    tunggu("^IsiJadwalKirim$")
    if cari("^Belanja$") is not None:
        gagal("catatan tidak terhapus")
    ketuk(tunggu("^Tutup$"))
    sh(f"am start -W -n {PAKET}/.PopupReferensi --es jenis referensi")
    tunggu("^Referensi$")
    if cari(r"^\+$") is not None:
        gagal("deretan judul muncul di pop-up Referensi")
    foto("popup-referensi")
    print("OK pop-up Catatan")
    sys.exit(0)
print(adb("install", "BukuKerja.apk").decode())
lama = versi()
print("terpasang", lama)
buka()
time.sleep(5)
if not kandidat:
    tunggu(r"^Nanti$")  # pemberitahuan wajib muncul
if cari(r"^Nanti$") is not None:
    foto("pemberitahuan")
    ketuk(tunggu(r"^Nanti$"))
ketuk(tunggu(r"^(\+ Bab|Tambah bab)$"))
sh("input text RapatUji")
ketuk(tunggu(r"^Tambah$"))
if cari(r"^\+ Sub bab$") is not None:  # hanya ada di versi lama: uji penggabungan
    ketuk(tunggu(r"^\+ Sub bab$"))
    sh("input text SubLama")
    ketuk(tunggu(r"^Tambah$"))
    punya_sub_lama = True
else:
    punya_sub_lama = False
ketuk(tunggu("RapatUji"))
mulai_edit()
sh("input text CatatanPenting123")
time.sleep(2)
kembali_ke_daftar()
foto("sebelum-update")

if kandidat:
    sh(f"am force-stop {PAKET}")
    print(adb("install", "-r", "Kandidat.apk").decode())
else:
    update_lewat_aplikasi(lama)
print("OK update", lama, "->", versi())
assert versi() != lama
time.sleep(3)
buka()
if punya_sub_lama:
    tunggu("SubLama")
    print("OK sub bab lama tetap ada")
foto("daftar-setelah-update")
ketuk(tunggu("RapatUji"))
tunggu("CatatanPenting123")
print("OK catatan masih ada setelah update")

# Blok kata pertama dengan tekan lama, lalu jadikan sub bab
x1, y1, x2, y2 = map(int, re.findall(r"\d+", kotak_isi().get("bounds")))
sh(f"input swipe {x1 + 190} {y1 + 34} {x1 + 190} {y1 + 34} 900")
time.sleep(2)
foto("blok")
ketuk(tunggu("^Jadikan sub bab$"))
foto("jadi-sub-bab")
kembali_ke_daftar()
ketuk(tunggu("CatatanPenting123"))
tunggu(r"^Buku Kerja$")
foto("lompat-ke-baris")
print("OK sub bab dari blok tulisan")

# Ketuk 1x hanya membaca, 2x mengedit
x1, y1, x2, y2 = batas(kotak_isi())
sh(f"input tap {(x1 + x2) // 2} {y1 + 900}")
time.sleep(2)
if keyboard() or cari("^Simpan dan selesai") is not None:
    gagal("ketuk 1x sudah masuk mode edit")
mulai_edit()
tunggu("^Simpan dan selesai mengedit$")
foto("mode-edit")
print("OK ketuk 2x untuk mengedit")

ENTER, BARIS, KIRI = "input keyevent 66", 68, 104  # tinggi baris dan letak kotak centang di layar pixel_6
sh(ENTER)
ketuk(tunggu("^Centang, titik, angka$"))
foto("pilihan-daftar")
ketuk(tunggu("^Kotak centang$"))
sh("input text Beras")
sh(ENTER)
sh("input text Gula")
harus_ada("CatatanPenting123\n☐ Beras\n☐ Gula")
sh(ENTER)
sh(ENTER)
ketuk(tunggu("^Centang, titik, angka$"))
ketuk(tunggu("^Angka berurutan$"))
sh("input text Satu")
sh(ENTER)
sh("input text Dua")
harus_ada("☐ Gula\n1. Satu\n2. Dua")
foto("daftar")
# Keyboard layar (bukan tombol fisik): ketik beberapa huruf lalu Enter
for x, y in KEYBOARD_HURUF:
    sh(f"input tap {x} {y}")
    time.sleep(.4)
sh("input tap %d %d" % KEYBOARD_ENTER)
time.sleep(2)
foto("keyboard-layar")
print("OK daftar:", repr(harus_ada("\n3. ")))
ketuk(tunggu("^Undo$"))
if "\n3. " in kotak_isi().get("text"):
    gagal("undo tidak mengurungkan Enter")
ketuk(tunggu("^Redo$"))
harus_ada("\n3. ")
print("OK undo redo")

# Gaya huruf hanya untuk yang diblok
sh(f"input swipe {x1 + 190} {y1 + 34} {x1 + 190} {y1 + 34} 900")
time.sleep(2)
ketuk(tunggu("^Gaya huruf$"))
for gaya in ("Tebal", "Miring", "Stabilo hijau", "Stabilo kuning"):
    ketuk(tunggu(f"^{gaya}$"))
foto("gaya-huruf")
ketuk(tunggu("^Undo$"))  # kuning batal, kembali hijau
ketuk(tunggu("^Simpan dan selesai mengedit$"))
time.sleep(1)
if keyboard() or cari("^Simpan dan selesai") is not None:
    gagal("tombol simpan tidak menutup mode edit")
print("OK simpan menutup mode edit")
sh(f"input tap {x1 + KIRI} {y1 + 34 + BARIS}")
time.sleep(2)
harus_ada("☑ Beras\n☐ Gula")
if keyboard():
    gagal("mencentang memunculkan keyboard")
foto("dicentang")
print("OK centang dengan ketukan")

ketuk(tunggu("^Menu"))
foto("menu")
ketuk(tunggu("^Cetak PDF halaman ini$"))
time.sleep(8)
foto("layar-cetak")
if cari("^Select a printer$") is not None:
    ketuk(tunggu("^Select a printer$"))
    ketuk(tunggu("(?i)^save as pdf$"))
    time.sleep(4)
ketuk(tunggu(r"(?i)^save to pdf$", 60))
ketuk(tunggu(r"(?i)^save$"))
time.sleep(5)
nama = sh("ls /sdcard/Download/*.pdf /sdcard/Documents/*.pdf 2>/dev/null").strip().splitlines()
pdf = adb("exec-out", f"cat '{nama[0]}'") if nama else b""
with open("layar/cetak.pdf", "wb") as f:
    f.write(pdf)
if not pdf.startswith(b"%PDF") or len(pdf) < 3000:
    gagal(f"PDF {nama} {len(pdf)} byte")
print("OK cetak PDF", nama, len(pdf))
tunggu("CatatanPenting123")
kembali_ke_daftar()

ketuk(tunggu("^Pilih buku$"))
ketuk(tunggu("Buku baru"))
sh("input text BukuDua")
ketuk(tunggu("^Buat$"))
tunggu("Buku masih kosong")
ketuk(tunggu("^Pilih buku$"))
foto("pilih-buku")
ketuk(tunggu("^Buku Kerja$", kelas="Button"))
tunggu("RapatUji")
print("OK beberapa buku")

ketuk(tunggu("^Menu"))
ketuk(tunggu("^Cadangkan semua buku$"))
ketuk(tunggu(r"(?i)^save$"))
time.sleep(3)
berkas = sh("cat /sdcard/Download/buku-kerja-*.json /sdcard/Documents/buku-kerja-*.json 2>/dev/null")
if "CatatanPenting123" not in berkas or "BukuDua" not in berkas:
    foto("GAGAL")
    sys.exit("GAGAL: isi cadangan " + berkas[:500])
for perlu in ('"miring"', '"tebal"', '"hijau"', "☑ Beras"):
    if perlu not in berkas:
        gagal(f"{perlu} tidak ada di cadangan")
if '"kuning"' in berkas:
    gagal("undo stabilo tidak tersimpan")
print("OK cadangan tersimpan")
ketuk(tunggu("^Menu"))
ketuk(tunggu("^Pulihkan dari cadangan$"))
ketuk(tunggu(r"^buku-kerja-.*json"))
tunggu("2 buku akan ditambahkan")
foto("pulihkan")
ketuk(tunggu("^Pulihkan$"))
tunggu("RapatUji")
print("OK cadangan dipulihkan")

DAFTAR_ISI = "^Tambah bab$"
ketuk(tunggu("RapatUji"))
time.sleep(1)
sh("input swipe 800 1200 250 1200 200")
time.sleep(2)
if cari(DAFTAR_ISI) is not None:
    gagal("geser ke kiri memindahkan halaman")
sh("input swipe 250 1200 850 1200 200")
tunggu(DAFTAR_ISI, 10)
print("OK geser ke kanan kembali ke daftar isi")


def di_depan():
    return PAKET in sh("dumpsys activity activities | grep -m1 -i topResumedActivity")


sh("input keyevent BACK")
time.sleep(3)  # lewat 2 detik: hitungan mulai lagi
if not di_depan():
    gagal("sekali tekan kembali sudah keluar")
sh("input keyevent BACK")
foto("tekan-sekali-lagi")
time.sleep(.2)
sh("input keyevent BACK")
time.sleep(2)
if di_depan():
    gagal("tekan kembali 2x tidak keluar")
print("OK kembali 2x untuk keluar")
