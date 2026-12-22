# Radio FM Samsung

Radio FM **offline, tanpa data/internet** untuk HP Samsung yang punya chip FM
tetapi tidak diberi aplikasi Radio oleh Samsung.

Banyak Galaxy seri A/M sebenarnya punya tuner FM asli di dalamnya, hanya saja
aplikasi Radio bawaan tidak dipasang (mis. Galaxy A06 SM-A065F). Aplikasi ini
menyalakan tuner itu lewat layanan sistem Samsung `FMPlayer`
(`com.samsung.android.media.fmradio.SemFmPlayer`) melalui reflection.

## Fitur

- Frekuensi besar + garis geser 87,5–108,0 MHz
- Cari stasiun otomatis (◁◁ ▷▷) dan pindai semua stasiun
- Preset nama stasiun Cilacap, Purwokerto, Pangandaran, Kebumen, Banjar/Ciamis
- Favorit ★, nama stasiun tampil dari preset/RDS
- Suara dari earphone atau speaker
- Tetap bunyi di latar belakang dengan notifikasi
- Ukuran APK cuma ±29 KB, tanpa iklan, tanpa internet

## Cara pakai

1. Colok **earphone kabel** ke lubang 3,5 mm — kabelnya jadi antena.
2. Buka aplikasi, ketuk **▶**.
3. Ketuk preset, atau **Pindai stasiun**, atau geser garis frekuensinya.
4. Tombol **Speaker** memindah suara ke speaker (earphone tetap harus tercolok).

## Kompatibilitas

- Samsung dengan chip FM + layanan sistem `FMPlayer` (umumnya Galaxy A/M
  ber-jack 3,5 mm), Android 8.0 ke atas.
- Teruji di **Galaxy A06 (SM-A065F), Android 16**.
- HP tanpa chip FM (mis. seri S/Z flagship) tidak bisa — aplikasi akan
  menampilkan "HP ini tidak punya radio FM bawaan". Itu batas perangkat keras,
  bukan sesuatu yang bisa diperbaiki aplikasi mana pun.
- Preset stasiun disesuaikan untuk wilayah Cilacap dan sekitarnya; di daerah
  lain pakai Pindai/cari otomatis lalu simpan ke Favorit.

## Unduh

APK siap pasang ada di halaman **Releases**.

## Build sendiri

Butuh JDK 17 dan Android SDK (build-tools 34.0.0, platform android-34):

```bash
export JAVA_HOME=/path/ke/jdk17
export ANDROID_HOME=/path/ke/android-sdk
./build.sh
```

Hasilnya `RadioFM-v10.apk`, ditandatangani dengan keystore lokal yang dibuat
otomatis saat build pertama.

## Lisensi

MIT — bebas dipakai, diubah, dan dibagikan.
