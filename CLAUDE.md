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

## SCP-575 (Yırtıcı Karanlık)
- **Asıl mekanik:** Orada bir şey olup olmadığının net anlaşılamaması. Oyunda **gerçek bir yaratık yok** (kullanıcının kararı). Sunucu oyuncu başına görünmez bir nokta tutar (`scp575.Stalker`); sesler, darbeler ve geri tepme hep o noktadan gelir. Oyuncu bunun "yalnızca bir efekt" olduğunu anlamamalı.
- **Nerede:** `scpkorku:scp575_haunts` yapılarının (köy, malikâne, kale, antik şehir, iglo...) zifiri karanlık yerlerinde. Maden ocakları bilerek yok (çok yaygın). Işık seviyesi 2 ve altı karanlık sayılır (`Scp575.DARK_MAX`).
- **Aşamalar (kullanıcının son kararı, 05:35):** Karanlıkta 1,5 sn kalınca fark eder. Yarım sn yalnız sesler, 2. saniyede karanlık çöker. Sonra **15-20 sn oyuncuyla oynar**: 3-6 blok çevresinde dolaşıp ayak sesi verir, 2,5-5 sn'de bir ışık söndürür, arada üstüne koşar gibi gelip son anda vazgeçer; vurmaz. Ardından hırlar ve 2 sn sonra av başlar. Av başta ılımlı: koşan oyuncudan yavaş (3,4 blok/sn), 2,5-4,5 sn'de bir 1,5 kalp, vurunca karanlığa çekilip dolaşır. **Kızışma:** av süresince (ışıkta beklerken de) 90 sn'de tam kızışır: 6,4 blok/sn, ~1 sn'de bir 2,5 kalp, daha güçlü geri tepme, daha sık hırıltı. Yuvada 10+ kemik kalıntısı varsa her darbe +1 kalp. Işığı bırakınca 0,75 sn içinde gelir.
- **Karanlık:** `client.DarknessFog`. Efekt varken ve oyuncu karanlıktayken 2,5 blok ötesi simsiyah sis; ışık seviyesinden bağımsız. Ana elde ışık tutan 6 blok görür; aydınlığa yaklaştıkça sis açılır.
- **Gizli efekt:** `PredatoryDarknessEffect` yalnız istemciye "karanlık çöktü" der. Simgesi envanterde ve ekranda görünmez, süt silmez.
- **Işık (kullanıcının kararı):** Ana elde ışık (ışık değeri 10 ve üstü bir blok eşyası) tutana saldırmaz; sol el sayılmaz. Işığı bıraktığı an saldırabilir. Yere konan ışık çevresini korur, ama karanlık ışığın kenarından yer: 5-17 sn'de bir noktaya en yakın ışığı söndürür. Meşale, mum, kamp ateşi hep söner (`scp575_weak_lights`); fener, ışıltı taşı gibi güçlüler her denemede %25 (`scp575_strong_lights`).
- **Kaçış (kullanıcının kararı):** Av **gün ışığına çıkana kadar** bitmez (gündüz, gökyüzü görünen yer). Fark etmek yapı içinde olur ama peşine düştü mü dışarıya da izler; ışık kaynağı olmayan yerde ay ışığı korumaz (`Scp575.isShadow`, açık hava gece ışığı 4). Aydınlıkta ve ışık tutarken saldırmaz, ışığın kenarında dolaşıp ışıkları söndürür. "Tedavi yok" kuralının "kaçış da yok" diye okunması reddedildi: ışık korur, gün ışığı kurtarır.
- **Kalsiyum (kanon + kullanıcının kararı):** Etiket `scpkorku:scp575_calcium`: kemik bloğu, kalsit ve **Kalsiyum Sıvası** (`calcium_plaster`; 1 kemik tozu + 8 çakıl ya da kırık taş → 8 blok, kemik bloğu pahalı olduğu için). İçinden geçemez, arkasındakine vuramaz, köşeden çapraz da sızamaz. Çarpışma kutusu yok (tek nokta). Normal duvarlardan geçmeye devam eder (kullanıcının kararı); önünde kalsiyum varsa sınırlı bir yol aramasıyla (24 blok, 6000 blok) etrafından dolanıp kapıdan ya da 1x1 delikten sızar. Delik aydınlıksa geçmez. Avının yanında kalmak ister: dolaşacağı yeri arada kalsiyum olmayan yerlerden seçer (kalsiyum odaya giren oyuncunun peşinden içeri girer). Kapalı kalsiyum odada ışıksız kalınca saniyede bir duvar dövme sesi (scp575.thrash: zombi kapı vurma + warden darbesi, düşük perde; ara ara hırıltı) ve mürekkep çıkarır (kapandığı anlaşılsın).
- **Kalsiyum kapanı (yenme yolu, kullanıcının kararı):** `CalciumTrap`. Karanlık her yüzü kalsiyum olan kapalı bir odadayken (en çok 256 blok, yüzden yüze dolgu; köşeler serbest) içeride ışık (değeri 10+) yanarsa hapsolur: yakalanma çığlığı (`scp575.contained`), mürekkep ve kül, "hapsoldu" yazısı, av biter. Işık konduğu an ve saniyede bir yoklanır (şalterli lamba da olur). Mühürlüyken uzaktaki oyuncunun yanına ışınlanamaz. Yakalandığı yapı kalıcı olarak temizlenir (`SavedData`, dosya `scpkorku_scp575_contained`): orada bir daha fark etmez, yuva büyümez. Duvara gömülü ışığın arkası da kalsiyum olmalı.
- **Karanlığa vurmak:** Sesin geldiği yöne vurursa (boşluğa: `Scp575Network` paketi, bloğa: sunucu olayı) "bir şeye çarptın" sesi çıkar, karanlık 1,5-2,5 sn geri çekilir.
- **Yuva:** Bu yapılarda oyuncunun görmediği zifiri karanlık köşelere yavaş yavaş Kemik Kalıntısı birikir (uyarı işareti; üstüne basınca çatırdar). Yakındaki mob'ları da yer (iskeletler hariç; yalnız bir oyuncunun peşindeyken, 6 blok içinde, 4-8 sn'de bir aday). Öldürmek bir sahnedir (kullanıcının seçimi, oyuncu korksun diye): (1) canlı panikle kaçar, peşinden adımlar gelir, ışığa ulaşırsa kurtulur; (2) yakalanınca çırpınıp bağırarak oyuncudan uzağa en karanlık köşeye sürüklenir (~3 sn) ve orada ölür; (3) sonra 3-5 sn her şey susar, ardından oyuncunun tam arkasında çiğneme sesi. Bu sırada oyuncuya saldırmaz. Ölen canlıdan yalnız kemik ve kemik kalıntısı kalır (oyuncu eşyalarına dokunulmaz). Doku kemik parçaları (kullanıcı tozu beğenmedi), 4 rastgele dönüş.
- **Sesler:** `sounds.json`'daki `scp575.*` girdileri elle yazılır (üretici betik bu dosyaya dokunmaz, ölüm ekranı sesleri de orada); vanilla ses olaylarına bağlanır (dosya kopyalanmaz), altyazıları kendine özgü. Ayak sesleri noktanın altındaki zeminin kendi basma sesi, kalın; avlanırken sıklaşır. Mağara uğultusu (`ambient.cave`) yalnızca ilk aşamada ve seyrek (kullanıcı azaltılmasını istedi). Avlanırken hırıltı.
- **Ambiyans:** `client.DarknessAmbience`. Efektin gücü tehlikeyi taşır (0 karanlık çöktü, 1 avlanıyor, 2 dört bloktan yakın). Kafanın içinde döngüdeki uğultu tehlikeyle yükselir; avlanırken kalp atışı, yaklaşınca hızlanır.
- **Uyanış sesi:** Karanlık çöktüğü an (efekt ilk geldiğinde) `scp575/awaken.ogg` bir kez çalar (SS-out, yapay zekayla üretildi; 59 sn, 52. saniyede patlama). Çalarken uğultu kısılır; av biterse 2 sn'de söner. İstemcide kayıtsız ses olayı (`DossierSounds` gibi).
- **Işık konunca:** Yanına (10 blok) ışık konursa sönen bir çığlık atar, yerinde kara mürekkep dumanı savrulur, 2-3 sn uzaklaşır (6 sn bekleme). Çığlık ve uğultu açık lisanslı (CC0) dosyalar: `assets/scpkorku/sounds/scp575/`, kaynakları `PHOTO_CREDITS.md`'de.
- **Söndürülen ışık (kullanıcının kararı):** Meşale, fener gibi LIT özelliği olmayan ışıklar söndürülünce eşya bırakmadan yok olur (yeniden konamaz). Kamp ateşi ve mum sönük halde kalır.
- **Zorluk (kullanıcının kararı):** Huzurlu dahil her zorlukta can alır; hasar zorlukla ölçeklenmez.
- **Oyun kuralı:** `/gamerule scp575Hunt false` kapatır.

## Öğrenilen tuzaklar
- Forge `setupOverlayRenderState` HUD çizmeden önce shader rengini beyaza sıfırlar. HUD öğesini boyamak için Pre olayını iptal et, hazırlığı kendin yap, rengi ondan sonra ayarla ve çizimi çağır (bkz. `ClientEvents`).
- Efekt tick'i (`applyEffectTick`) içinden başka efekt ekleme; aktif efekt listesi o sırada dolaşılıyor. Yavaşlatmayı attribute modifier ile yap.
- AreaEffectCloud'un efekt kopyalama davranışına güvenme; bulutu etiketle ve etkisini kendin uygula.
