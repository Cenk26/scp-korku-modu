# SCP Korku Modu

Kullanıcıyla birlikte yapılan bir Minecraft SCP korku modu. Kullanıcı SCP'leri tarif eder, Claude tasarlayıp kodlar.
Kullanıcıyla **Türkçe** konuş.

## Kullanıcının tercihleri (önemli)
- **Kodu sıfırdan yazma.** Değişiklik istenince mevcut kodu düzenle.
- SCP'yi **kullanıcının tarifine göre** yap. Tarif eksikse kanona yakın bir öneri sun, ama karar kullanıcının.
- **Tedavi yok:** "Kapana her türlü ölüm var." Serum, ilaç ya da iyileşme ekleme.
- Önlem ve eşyalar **çok abartılmasın**. SCP-009'da tek gerçek önlem Soğutucu.
- Korku atmosferi önemli: mesajlar, sesler, parçacıklar, ölüm sahnesi (ör. donmuş heykel).
- Kullanıcı test oyununda (runClient) dener, sonra küçük düzeltmeler ister.

## Proje
- Kod `scp-korku/` klasöründe. Sürümler: **Forge 1.20.1 (47.4.0)**, official mappings, Java 17.
- Mod kimliği `scpkorku`, Java paketi `com.scpkorku`.
- Bütün kayıtlar (blok, eşya, efekt, varlık, feature, sekme) `ModRegistry.java` içinde.
- Her SCP kendi paketinde: `com.scpkorku.scp009`, sıradakiler `com.scpkorku.scpXXX`.
- İstemci kodu (renderer, HUD, ekran olayları) `com.scpkorku.client` içinde.
- SCP içerikleri CC BY-SA 3.0. Mod lisansı ve `mods.toml` credits satırı buna göre; yeni SCP eklenince credits'i güncelle.

## Derleme ve test
- JDK 17 kurulum gerektirmeyen zip olarak şurada: `%LOCALAPPDATA%\Programs\MicrosoftJDK17\jdk-17.0.21.1+2`. `%USERPROFILE%\.gradle\gradle.properties` içindeki `org.gradle.java.home` bunu gösteriyor. Depo herkese açık olduğu için bu yolu projedeki `gradle.properties`'e yazma.
- `scp-korku` klasöründe:
  - Derleme: `.\gradlew.bat build --console=plain`. Çıktı `build/libs/scpkorku-<sürüm>.jar`.
  - Test oyunu: `.\gradlew.bat runClient --console=plain`. Arka planda başlat; yüklendiğini `run/logs/latest.log` içindeki "Sound engine started" satırından anla.
  - Kontrol: hata için `run/logs/latest.log` ve `run/crash-reports/`. Kullanıcının oyunda ne yaptığı `[CHAT]` satırlarında görünür.
- Forge kaynak kodu API'leri doğrulamak için: `%USERPROFILE%\.gradle\caches\forge_gradle\maven_downloader\net\minecraftforge\forge\1.20.1-47.4.0\forge-1.20.1-47.4.0-sources.jar`.

## Dokular ve JSON
- PNG dokular, modeller, blockstate'ler, tarifler, loot table'lar, etiketler ve worldgen JSON'ları `tools/generate_assets.py` ile üretilir (saf Python, Pillow gerekmez). Elle düzenleme; betiği düzenleyip `py tools/generate_assets.py` çalıştır (bu bilgisayarda `python` komutu yok).
- Dil dosyaları elle yazılır: `assets/scpkorku/lang/tr_tr.json` ve `en_us.json`. İkisini de güncelle.
- Vanilla dokuları kopyalama; gerekiyorsa vanilla dokuyu oyun içinde boyayarak kullan.

## Ölüm ekranı (dosya masası)
- `client/DossierDeathScreen`: vanilla ölüm ekranının yerine açılır. Neredeyse siyah bir masada açılı (perspektifli) duran gerçekçi dosya; solda fotoğraflar, sağda SCP bilgileri, en altta yeniden doğma düğmeleri. Düğme davranışı vanilla'dan gelir.
- **Kullanıcının kararları:** Lamba ya da fener görünmez, yalnızca ışığı var. Büyüteç, kalem, mektup ve skor yok. Yazılar daktilo (Courier Prime). Minecraft görünümünden ve seslerinden uzak, gerçekçi olacak.
- **Açılış:** Kapalı dosya masaya fırlar (kapakta "SCP CONTAINMENT BREACH"), kapak açılır, üç sayfa çevrilir, SCP dosyası ortaya çıkar (`drawOpening`, süreler `THROW` ... `STAMP_LAND` sabitleri). Tıklama ya da boşluk geçer.
- **Sesler:** Minecraft müziği ekran boyunca susar. Işık yanarken tiz uğultu (`DossierLoop`) duyulur, parlaklıkla birlikte kısılır. Sesler `DossierSounds` + `sounds.json`; hepsini `tools/GenerateSounds.java` hesaplayarak üretir (kullanımı dosyanın başında), `OggWriter.java` .ogg yazar.
- **Müzik:** Kullanıcı "Boş koridor"u seçti (`sounds/dossier/music.ogg`, kesintisiz döner). Dosya masaya düşünce yavaşça yükselir, ışık sönünce kısılır; oyunun Müzik ses ayarına bağlıdır. Ses dengesini kullanıcı dinleyip onayladı (uğultu 0.09, müzik 0.6); açılış, müzik ve karartma sıklığı da beğenildi, istenmeden değiştirme. Seçilmeyen üç parça `muzik-secenekleri/` klasöründe.
- Işık ara sıra titrer, bazen 2-3 saniye tamamen söner.
- Öldüren SCP'nin dosyası açılır ve "ÖLÜM SEBEBİ" damgası basılır; başka ölümlerde rastgele bir dosya gelir. Birden fazla SCP olunca dosyanın üstünde sekmeler çıkar.
- Dosya önce düz olarak bir dokuya çizilir, sonra açılı yatırılır. Konumlar "dosya birimi"yle verilir; fare `toBoard` ile bu birime çevrilir.
- Görseller: masa, dosya, kapak, sayfalar, sekme ve ataç `tools/render_dossier.ps1` (`dossier_scene.html`'i Edge ile PNG yapar); ışık, gölge ve yazı tipi JSON'ları `generate_assets.py`. Bakış açısı değişirse hem HTML hem `setupPerspective` değişmeli.
- **Yeni SCP eklenince:** `ScpDossier.ALL` listesine satır (fotoğraf sayısı 1-3), iki dil dosyasına `dossier.scpkorku.<id>.*` metinleri (kısa tut), `tools/prepare_photo.ps1 -Source ... -Id <id>` ile fotoğraf (ekler için `<id>_2`, `<id>_3`).
- Fotoğrafın lisansı CC BY-SA 3.0 ile uyumlu olmalı (SCP wiki sayfasının altındaki License Box'a bak). Kaynağını `PHOTO_CREDITS.md` ve `mods.toml` credits'e yaz.

## SCP-009 (Kırmızı Buz), bitti
- **Kırmızı Buz bloğu:**
  - Soğukta sabittir. Sıcakta buharlaşır: ateş, lav ya da kamp ateşi yanında hemen, ılık biyomda yavaş yavaş. Buharlaşınca zehirli kırmızı buhar bırakır.
  - Suya değince suyu kırmızı buza çevirir.
  - Kırılınca ya da patlayınca buhar bırakır.
  - Üstüne basan enfekte olur; koruyucu çizme bunu engeller.
- **Sarkıt:** Bir bloğun altından sarkar. Değen herkes enfekte olur, hiçbir ekipman korumaz.
- **Soğutucu:** Yerleştirilince önü oyuncuya döner, önündeki pervane döner (animasyonlu doku). 5 blok içindeki SCP-009 yayılmaz ve buharlaşmaz.
- **Buhar:** Etiketli bir AreaEffectCloud. İçindeki canlıları `Scp009Events.onLivingTick` enfekte eder; gaz maskesi engeller.
- **Enfeksiyon:** 1 dakika sürer, tedavisi yok, süt de işe yaramaz.
  - Yürüme hızı yavaş yavaş sıfıra iner.
  - 20. saniyede ayaklar donar: zıplanamaz, envanter açılamaz.
  - Sonunda ölüm.
  - Ekrandaki buzlanma ve donmuş kalpler kırmızıdır (normal toz karda mavi kalır).
- **Ölüm:** Ölen oyuncunun yerinde `FrozenStatueEntity` kalır. Oyuncunun kendi skini kırmızıya boyanmış ve üstü buz kabuklu; kaçmaya çalışır pozda, bir kolu ileri uzanmış. Dokunan enfekte olur, vurulunca parçalanıp buhar bırakır. Diğer canlıların yerinde blok kalır.
- **Doğal oluşum:** Yalnızca kar ve buzul biyomlarında, mağara girişlerinde (`RedIceFeature`). Komutla denemek için: `/place feature scpkorku:red_ice_patch`.
- **Diğer eşyalar:** Gaz maskesi, koruyucu çizme, numune kabı (bloğu güvenle taşımak için).
- **Oyun kuralı:** `/gamerule scp009Spread false` yayılmayı kapatır.

## Öğrenilen tuzaklar
- Forge `setupOverlayRenderState` HUD çizmeden önce shader rengini beyaza sıfırlar. HUD öğesini boyamak için Pre olayını iptal et, hazırlığı kendin yap, rengi ondan sonra ayarla ve çizimi çağır (bkz. `ClientEvents`).
- Efekt tick'i (`applyEffectTick`) içinden başka efekt ekleme; aktif efekt listesi o sırada dolaşılıyor. Yavaşlatmayı attribute modifier ile yap.
- AreaEffectCloud'un efekt kopyalama davranışına güvenme; bulutu etiketle ve etkisini kendin uygula.
