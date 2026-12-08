# RooR 2.0: QA laboratoriyasi uchun Mock Location (Android)

O'z yetkazib berish ilovangizni sinash uchun: xaritadan joy tanlaysiz, telefondagi barcha ilovalar (GPS, Network va Google Fused orqali) shu joyni ko'radi. Marshrut chizsangiz yo'l bo'ylab yuradi, boshqa test telefonlarga ham real vaqtda uzatiladi.

## Nima qiladi
- Foreground service (`location` turi, doimiy bildirishnoma, wake lock) har **1000 ms**da joylashuv yuboradi.
- `LocationManager` test provider'lari: GPS va Network (Android 12+ da `ProviderProperties`, eskilarida eski imzo).
- Google **Fused** mock rejimi (`setMockMode` / `setMockLocation`, `play-services-location`).
- Tabiiy telemetriya: 1.0-2.5 m mikro-siljish, aniqlik 3.5-8 m, balandlik asos + tebranish, to'xtab turganda tezlik 0.1-0.4 m/s, yo'nalish 0-360, vertikal/tezlik/yo'nalish aniqligi.
- Xarita: osmdroid (API kalit kerak emas). Bosib joy tanlash, koordinata yoki joy nomi bo'yicha qidirish (Nominatim).
- Marshrut (OSRM, onlayn), tezlik, oldinga-orqaga takrorlash.
- Boshqa telefonlarga uzatish: boshqaruvchi / qabul qiluvchi rejimlari + `server/` relay-serveri.
- "Mock location app" tanlanganini tekshiradi va Dasturchi sozlamalariga olib boradi. Batareya cheklovidan chiqarishni ham so'raydi.

## Fayllar
`MainActivity.kt`, `MockLocationService.kt`, `MockLocationEngine.kt`, `MockPermissionHelper.kt`, `Engine.kt` (marshrut simulyatsiyasi), `Osrm.kt` (OSRM + qidiruv), `SyncClient.kt` (WebSocket).

## APK yig'ish
**Android Studio:** papkani oching, Gradle sync tugagach Build > Build APK(s). Fayl `app/build/outputs/apk/debug/app-debug.apk`.

**GitHub orqali:** repoda `.github/workflows/build.yml` bor bo'lsa, loyiha fayllarini yuklash yetarli. Actions APK'ni yig'ib, Releases'ga qo'yadi.

## Samsung Galaxy A16'da yoqish
1. APK'ni o'rnating ("noma'lum manbalardan o'rnatish" ruxsatini bering).
2. Sozlamalar > Telefon haqida > Dastur ma'lumotlari > **Build raqami**ni 7 marta bosing.
3. Sozlamalar > Dasturchi parametrlari > **Soxta joylashuv ilovasini tanlash** > **RooR**.
4. RooR'ni oching, joylashuv va bildirishnoma ruxsatlarini bering.
5. Xaritadan joy tanlang va **Start RooR** ni bosing. Batareya cheklovi so'ralsa, ruxsat bering.
6. Tugatganda **Stop RooR**: test provider'lar olib tashlanadi, haqiqiy GPS qaytadi.

Ba'zi Samsung'larda GPS holati darhol almashmasligi mumkin: Google Maps'ni oching yoki samolyot rejimini 2 soniyaga yoqib o'chiring.

## Bir nechta telefon (laboratoriya)
1. Kompyuterda: `cd server && npm install && node server.js` (telefonlar bilan bir Wi-Fi'da).
2. Har bir test telefonda **Qabul qiluvchi** rejim: server `ws://KOMPYUTER_IP:8080`, bir xil xona kodi, o'z ID (`kuryer1`, `kuryer2`...).
3. Boshqaruvchi telefonda **Boshqaruvchi** rejim, "Maqsad ID" ga `kuryer1` yozib joy yoki marshrut tanlang. Bo'sh qoldirsangiz hammasiga yuboriladi.

## Muhim
- Android mock joylashuvni `Location.isMock()` bilan belgilaydi. RooR buni yashirmaydi, bu ataylab shunday. O'z ilovangizning **debug** versiyasida mock tekshiruvini o'chirib qo'ying, release'da yoqilgan qolsin.
- OSRM va Nominatim ommaviy serverlari faqat yengil sinov uchun. Jiddiy yuklamada o'zingizniki ishlating (`Osrm.kt` dagi `BASE`).
- Relay-serverda autentifikatsiya yo'q: xona kodi sir vazifasini bajaradi. Faqat lokal tarmoqda yoki o'z serveringizda ishlating.
- RooR yoqiq paytida boshqa ilovalar (Google Maps, Telegram va h.k.) ham soxta joyni ko'radi. Sinovdan keyin Stop bosing.
