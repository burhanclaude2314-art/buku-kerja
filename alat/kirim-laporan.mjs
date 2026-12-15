// Mengirim laporan ke Pesan masuk di aplikasi Buku Kerja.
//   node alat/kirim-laporan.mjs "Judul" "Isi laporan" [--pengirim "Nama"]
//   Isi "-" = dibaca dari stdin, untuk laporan panjang.
// Kunci pengirim dan kode kotak ada di luar repo: folder BUKU_KERJA_KUNCI, atau ../buku-kerja-kunci.
import { readFileSync } from 'node:fs';
import { createHash, sign } from 'node:crypto';
import { join, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const DB = 'https://buku-kerja-default-rtdb.asia-southeast1.firebasedatabase.app';
const FOLDER = process.env.BUKU_KERJA_KUNCI || join(dirname(fileURLToPath(import.meta.url)), '..', '..', 'buku-kerja-kunci');

const arg = process.argv.slice(2), i = arg.indexOf('--pengirim');
const pengirim = i >= 0 ? arg.splice(i, 2)[1] || '' : '';
const [judul, isiArg] = arg;
if (!judul?.trim() || isiArg === undefined) {
  console.error('Cara pakai: node alat/kirim-laporan.mjs "Judul" "Isi laporan" [--pengirim "Nama"]');
  process.exit(2);
}
const isi = isiArg === '-' ? readFileSync(0, 'utf8') : isiArg;

const kunci = JSON.parse(readFileSync(join(FOLDER, 'firebase-pengirim.json'), 'utf8'));
const kode = readFileSync(join(FOLDER, 'kode-kotak-pesan.txt'), 'utf8').replace(/[^A-Z2-9]/g, '');
if (kode.length !== 16) throw new Error('kode-kotak-pesan.txt tidak berisi kode 16 huruf.');

async function minta(nama, url, opsi) {
  const r = await fetch(url, { signal: AbortSignal.timeout(20000), ...opsi });
  if (!r.ok) throw new Error(`${nama} gagal (HTTP ${r.status}): ${(await r.text()).slice(0, 300)}`);
  return r.json();
}
async function token() { // kunci pengirim ditukar dengan izin sementara dari Google
  const b = o => Buffer.from(JSON.stringify(o)).toString('base64url'), kini = Math.floor(Date.now() / 1000);
  const badan = b({ alg: 'RS256', typ: 'JWT' }) + '.' + b({ iss: kunci.client_email, aud: kunci.token_uri, iat: kini, exp: kini + 600,
    scope: ['firebase.database', 'firebase.messaging', 'userinfo.email'].map(s => 'https://www.googleapis.com/auth/' + s).join(' ') });
  const assertion = badan + '.' + sign('RSA-SHA256', Buffer.from(badan), kunci.private_key).toString('base64url');
  return (await minta('Masuk ke Google', kunci.token_uri, { method: 'POST',
    body: new URLSearchParams({ grant_type: 'urn:ietf:params:oauth:grant-type:jwt-bearer', assertion }) })).access_token;
}

const headers = { authorization: 'Bearer ' + await token(), 'content-type': 'application/json' };
const { name: id } = await minta('Menyimpan laporan', `${DB}/kotak/${kode}/pesan.json`, { method: 'POST', headers,
  body: JSON.stringify({ judul: judul.trim(), isi, pengirim, waktu: { '.sv': 'timestamp' } }) });
console.log('Laporan tersimpan di kotak pesan.');

const topic = 'kotak-' + createHash('sha256').update(kode).digest('hex').slice(0, 40);
const ringkas = isi.replace(/[^\S\n]+/g, ' ').trim();
const potong = (t, n) => t.length > n ? t.slice(0, n - 1) + '…' : t; // batas Google 4 KB
try {
  await minta('Notifikasi', `https://fcm.googleapis.com/v1/projects/${kunci.project_id}/messages:send`, { method: 'POST', headers,
    body: JSON.stringify({ message: { topic, android: { priority: 'HIGH' }, // hanya "data": aplikasi sendiri yang menampilkan pop-up dan notifikasinya
      data: { pesan: id, judul: potong(judul.trim(), 150), isi: potong(ringkas, 500), pengirim: potong(pengirim, 80) } } }) });
  console.log('Notifikasi terkirim.');
} catch (e) { // laporannya sudah aman; muncul saat aplikasi dibuka
  console.error(String(e.message)); process.exitCode = 1;
}
