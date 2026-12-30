# SCP Korku Modu

Kullanıcıyla birlikte yapılan bir Minecraft SCP korku modu. Kullanıcı SCP'leri tarif eder, Claude tasarlayıp kodlar.
Kullanıcıyla **Türkçe** konuş.

## Kullanıcının tercihleri (önemli)
- **Kodu sıfırdan yazma.** Değişiklik istenince mevcut kodu düzenle.
- SCP'yi **kullanıcının tarifine göre** yap. Tarif eksikse kanona yakın bir öneri sun, ama karar kullanıcının.
- **Tedavi yok:** "Kapana her türlü ölüm var." Serum, ilaç ya da iyileşme ekleme.
- Önlem ve eşyalar **çok abartılmasın**. SCP-009'da tek gerçek önlem Soğutucu; kavanoz yetmez.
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
- Öldüren SCP'nin dosyası açılır ve "ÖLÜM SEBEBİ" damgası basılır. **SCP dışındaki ölümlerde "Doğal nedenler" dosyası açılır (kullanıcının kararı)**; fotoğrafı ve metni ölüm türüne göre değişir (`ScpDossier.naturalKind`, 11 tür: `photo_natural_<tür>.png`, `dossier.scpkorku.natural_<tür>.*`).
- **Sekmeler (kullanıcının kararı):** Yalnızca oyuncuyu o dünyada en az bir kez öldürmüş SCP'lerin dosyası seçilebilir; tek dosya varsa sekme çıkmaz. Kayıt `DeathRecord`'da: sunucuda oyuncu verisinde saklanır, ölünce istemciye gönderilir. Adı `scpkorku.` ile başlayan hasar türleri kendiliğinden yazılır.
- Dosya önce düz olarak bir dokuya çizilir, sonra açılı yatırılır. Konumlar "dosya birimi"yle verilir; fare `toBoard` ile bu birime çevrilir.
- Görseller: masa, dosya, kapak, sayfalar, sekme ve ataç `tools/render_dossier.ps1` (`dossier_scene.html`'i Edge ile PNG yapar); ışık, gölge ve yazı tipi JSON'ları `generate_assets.py`. Bakış açısı değişirse hem HTML hem `setupPerspective` değişmeli.
- **Yeni SCP eklenince:** `ScpDossier.ALL` listesine satır (fotoğraf sayısı 1-3), iki dil dosyasına `dossier.scpkorku.<id>.*` metinleri (kısa tut), `tools/prepare_photo.ps1 -Source ... -Id <id>` ile fotoğraf (ekler için `<id>_2`, `<id>_3`).
- Fotoğrafın lisansı CC BY-SA 3.0 ile uyumlu olmalı (SCP wiki sayfasının altındaki License Box'a bak). Kaynağını `PHOTO_CREDITS.md` ve `mods.toml` credits'e yaz.

## SCP-009 (Kırmızı Buz)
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
- **Doğal oluşum (kullanıcının isteği: "kocaman bir kırmızı buz mağarası"):** Karlı biyomların altında `scpkorku:red_ice_cave` yapısı. Eski mağara ağzı öbekleri kalktı.
  - Yerini ve şeklini `RedIceCaveStructure`, bloklarını `RedIceCavePiece` belirler: üç boşluktan bir salon, üç yan oda, yüzeye çıkan tünel (suya çıkmaz). Sıklığı `structure_set/red_ice_caves.json`.
  - Chunk'lar ayrı üretilir: parçadaki rastgelelik yalnız konumdan ve tohumdan gelmeli. Yapı son adımda (`top_layer_modification`) konur; kırmızı buzun arkasındaki normal buz kabuğu suyu ve lavı uzak tutar.
  - İçinde ölü köylü ve hayvan heykelleri (`FrozenStatueEntity.Kind`). Köylüler çıkışa dönük, kaçarken donmuş. Zemindeki normal buz adalarına basmak güvenli.
  - Denemek için: `/locate structure scpkorku:red_ice_cave` ya da `/place structure scpkorku:red_ice_cave`.
- **Günlük (`RedIceDiary`, metni kullanıcının):** Mağaraya 700 bloktan yakın köy ve igloların sandıklarında çıkar (her köyde ilk açılan sandıkta kesin, ötekilerde %20). Son sayfası mağaranın yönünü ve uzaklığını söyler (Claude'un eklemesi). Denemek için: `/loot give @s loot minecraft:chests/igloo_chest`.
- **Kavanoz yetmez (kullanıcının kararı, `FilledSampleContainerItem`):** Dolu kap 3 dakika dayanır; çöl gibi sıcak biyomda iki kat hızlı, ateş ve lav yanında 5 saniyede çatlar, soğutucu yanında süresi durur. Çatlayınca taşıyanı enfekte eder (maske ve çizme korumaz), buhar bırakır. Sandıkta da süre işler; yere koyup yeniden almak süreyi tazelemez.
- **Muhafaza (`RedIceCaves`, `CoolerRoom`):** Mağaranın altı odası altı "damar"dır. Kap bir buza değince o odanın bütün buzunu çeker (Claude'un çözümü: binlerce blok tek tek taşınmasın), geride normal buz ve zararsız heykeller kalır.
  - Buz, 3 dakika içinde soğutuculu odaya konmalı: her yanı kapalı (kapı ve cam duvar sayılır), en çok 600 blok, aynı odada ve 5 blok yakında Soğutucu. Oda sonradan tamamlansa da sayılır.
  - Kap kırılır, buz yok olur ya da kap kaybolursa damar mağarada yeniden büyür.
  - Altısı aynı anda odadaysa mağara muhafaza altındadır. Oda 60 saniye bozuk kalırsa firar.
- **Vaka panosu dalı (`RedIceCase`):** Kanıtlar günlük (okununca), heykeller (yaklaşınca) ve cam (kap çatlayınca ya da ilk buz odaya konunca); muhafaza ve firar da buradan bildirilir. Metinleri `case.scpkorku.scp009.*`.
- **Diğer eşyalar:** Gaz maskesi, koruyucu çizme, numune kabı (bloğu 3 dakikalığına taşımak için).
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

## SCP-1861 (HMS Wintersheimer'ın Mürettebatı), bitti (5 bölüm, kullanıcı deneyip beğendi)
- **Onaylanan plan (5 bölüm):**
  1. Kanlı yağmur, sis, sesler, dalgıçlar, denizaltının dışı (yapıldı).
  2. Denizaltının içi: uzayıp giden koridor, su basması, giysi (yapıldı).
  3. Su dünyası: dünyanın su altındaki kopyası, gözsüz cesetler, yaklaşık 10 dakika sonra çan. **Yaratık yok** (kullanıcının kararı) (yapıldı).
  4. Dalgıç olarak geri dönüş (yapıldı).
  5. Son: giysiden su, iki göz ve dişler boşalır; eşyalar düşer. Sonraki yağmurlarda senin adını taşıyan bir dalgıç gelebilir (yapıldı).
- **Kullanıcının kararları:** Yağmurdan kurtulmak mümkün ama ustalık ister (kaçarak, yükseğe çıkarak ya da gömülerek; hiçbiri tam güvenli değil). Yağmur ortalama 7 Minecraft gününde bir gelir. Müzik gramofon (`scp1861.music`); seçilmeyenler `muzik-secenekleri/scp1861/` klasöründe.
- **Olayın akışı (`BloodRain`, süreler `Scp1861`'de):** Yağmur kızarır, sis çöker. 20. saniyede yakındaki büyük suda denizaltı yükselir, 38. saniyede dalgıçlar gelir. 8 dakika sürer. Bitmeye 70 saniye kala son düdük: konuşanların yarısı döner, yarısı zorbalaşır. Son 12 saniyede denizaltı dalar. Büyük su yoksa olay başlamaz. Yarıçap 220 blok.
- **Dalgıçlar (`DiverEntity`, davranış `DiverGoal`):** Ölmezler; vurmak sendeletir. Yağmurun dışında 5 saniyede yığılır, 60 saniyede suya dönüşürler. Huyları:
  - Sakin ve yalvaran: konuşur, kapıyı çalar, zamanla ya da vurulunca zorbalaşabilir.
  - Zorba: 5-8 saniye uyarır, sonra yakalayıp hızla denizaltıya sürükler. Eğilmek kurtarmaz; tek dalgıç tutuyorsa 6 vuruş kurtarır. Kapağa varınca kapak açılır ve içeri alınırsın.
  - Köpek gibi olan: havlar, çevrende koşar, kapıyı tırmalar. Bebek gibi olan: emekler, ağlar; ağlaması zorbaların sabrını tüketir.
- **Konuşma (kullanıcının kararı):** Bir oyuncunun çevresinde 6-7 saniyede bir söz duyulur (`Scp1861.TALK_EVERY`); son duyulan 14 söz tekrarlanmaz. Sürükleme, kapak gibi olaylara bağlı sözler daha kısa bekler.
- **Kızdırma (kullanıcının kararı):** Sakin dalgıç 3 vuruşta zorbalaşır; vurulan zorba 2-3 saniyede yakalamaya gelir. Zorba 2,5 saniyede bir kereden çok sendelemez, vurarak yerinde tutulamaz.
- **Toplu tutma (kullanıcının kararı):** Konuşabilen dalgıçlar yardıma koşar, 4 kişiye kadar birden tutar (yardımcılar tutanın yolcusudur, `DiverEntity.join`). Bir yardımcı bile varsa tutulan kendi vuruşuyla kurtulamaz, dışarıdan biri vurabilir.
- **Tırmanma ve kazma (kullanıcının kararı, `DiverBreach`):** Yol bulamayan dalgıç 1,5 saniye sonra duvara tırmanır; zorba ve köpek (yalnız yumuşak blok) kazar. Taş yaklaşık 2 saniye, obsidyen 45 saniye dayanır. Tırmanırken vurulan düşer. `mobGriefing` kapalıysa kazmaz. Sakin ve yalvaran kazmaz.
- Dalgıçlar bota ve vagona binmez (`canRide`).
- **Yüzerek geliş (kullanıcının kararı: "daha havalı"):** Derin suda (2+ blok) yüzeyin altından yatay süzülürler; başlıklarından solgun yeşil ışık sızar, yüzeyde iz kalır. 17 blokta bir kez durup yalnız başlıklarını sudan çıkarır, 2,5-4 saniye bakar, yeniden dalar; kıyıdan üstlerinden su boşanarak yürüyüp çıkarlar (`DiverGoal.swim`, `DiverEntity.swimTravel`). Yakında derin su varsa oradan gelirler.
- **Denizaltı (`SubmarineEntity`):** Üstünde yürünür (8 çarpışma parçası). Sallantısı yalnızca görüntüde; çarpışmaya ekleme, istemci ile sunucu ayrışır.
- **Görüntü:** `client.BloodRainSky` overworld'ün yağmur çizimini, sisini ve ışık rengini değiştirir.
- **Denizaltının içi (2. bölüm):** Ayrı boyut `scpkorku:scp1861_submarine`. Her yolculuk bir `Voyage`: x ekseninde 8 blokluk parçalardan uzayan koridor, önünde ve arkasında sürekli yenisi örülür, giriş kapağı uzaklaşınca kaybolur. Süreler `Scp1861`'de.
  - Sıra: kapak kapanır; bir dalgıç giysi getirir (almazsan ayağına bırakır); 32. saniyede su basmaya başlar, lambalar tek tek söner. Giysi giymeyen boğulur (`scp1861_drown`, su altında nefes iksiri işe yaramaz), ölünce eşyaları kıyıya vurur. Su dolduktan 12 saniye sonra çan çalar, iki parça ötede yanan lambanın altında çıkış kapağı belirir.
  - **Beklemek de olur:** Kapağa yürümeyeni 25 saniye sonra su kendisi dışarı çeker (`Voyage.pull`). Kullanıcı ilk denemede "bir şey olmadı" demişti; varış hep kendiliğinden çözülmeli.
  - Koridorun karanlığını kullanıcı beğendi, değiştirme.
  - Su, `InteriorBlock`'un FLOOD özelliğidir (akmaz, seviyeyi `Voyage` verir). İçeride blok konmaz.
  - Giysi (`DivingSuitItem`) göğüs yuvasına giyilir, basılı tutarak. Başlık camı, yeşil ışık, giysili görünüş ve sis `client.SubmarineInside`.
  - Boyut eklendiği için dünya açılırken bir kez "deneysel ayarlar" uyarısı çıkar; normal.
- **Sıvıya dönüşme (kullanıcının isteği, `Melting` + `client.MeltView`):** Giysi 3 saniye giyilince kilitlenir. Sonra çıkaran 8 saniyede sıvıya dönüşür; geri dönüşü yok, o sırada başka hiçbir şey öldüremez. Göz hizası yere iner, can sessizce akar, eller tutmaz, ekran `shaders/program/melt.fsh` ile aşağı akıp kırmızı sıvıya gömülür. Yaratıcı mod etkilenmez. Hasar türleri `scp1861_dissolve`, `scp1861_lost` (çanı kaçıran) ve `scp1861_dried` (yağmur dinince); hepsi `Melting.Cause`.
- **Su dünyası (3. bölüm, `Depths`):** Ayrı boyut `scpkorku:scp1861_depths`, kendi başına boştur. `Drowning`, oyuncunun çevresindeki üst dünya parçalarını kopyalar: hava suya, çimen deniz otuna, lav bazalta döner; ateş ve meşale söner, fenerler yanar. Sandıklar boş gelir. Kimse yokken inen güncel dünyayı bulur. Denizaltının altından, bindiği yerin yakınına iner.
  - **Bedenler (`BodyEntity`):** Yüzleri düz deri. Zarar vermez, peşinden gelmez; yalnızca bakılmıyorken yüzlerini oyuncuya çevirir. Köylülerin bulunduğu yerde köylü bedeni, oyuncunun kendi yatağında kendi bedeni (skini, yüzü silinmiş) durur. Denizciler sisin kıyısında belirir, zamanla çoğalır.
  - Ara sıra fısıltı, inilti, yukarıdan inen beden ya da kısa bir düşünce yazısı (`Depths.happen`). Blok konmaz, yatakta uyunmaz, acıkılmaz.
  - **Çan:** 10 dakika sonra denizaltı 18-28 blok öteye iner, 2 dakika bekler; altına giren alınır. Kaçıranın camı çatlar ve sıvıya dönüşür.
- **Dalgıç olarak dönüş (4. bölüm, `Returned`):** Çana yetişen, kendi kıyısında yeni başlayan bir kanlı yağmurla sudan çıkar (`SubmarineInterior.comeBack`, `BloodRain.welcome`). Kıyı, yürüyerek çıkılabilecek yerden seçilir (`landing`). O sırada başka yerde yağmur yağıyorsa yeni yağmur başlamaz; kendi kıyısı yerine o yağmurun denizaltısının yanında çıkar, yoksa kuruyup ölürdü (`landingNear`).
  - Giysi çıkmaz (çıkaran erir), hiçbir şey yaralamaz (başka SCP'ler hariç), yaratıklar saldırmaz. Can ve açlık gösterilmez; **başlıktaki su çizgisi kalan süreyi gösterir**, sıfırlanınca ölür.
  - Adı görünmez; yazdığı söz yalnızca yakındakilere, öteki dalgıçlarınki gibi "Dalgıç: ..." diye gider. Arkadaşını kandırmak ya da uyarmak böyle olur.
  - Köylüler ondan kaçar. Köylüye ya da oyuncuya sağ tıklayınca kolundan tutar, denizaltına yaklaşınca teslim eder; tutulan oyuncu 6 vuruşta kurtulur. Kapak ona kendisi için açılmaz.
  - Her teslim yağmuru 45 saniye uzatır (en çok baştaki süreye kadar). Teslim edilen köylü 30 saniye sonra dalgıç olarak çıkar. (Bu ikisi Claude'un eklemesi; kullanıcı henüz yorumlamadı.)
  - Öteki dalgıçlar ona saldırmaz; götürecek başka kimse yoksa ona eşlik eder, son düdükte onu bırakıp döner.
  - Yağmurun dışında 8 saniyede kurur. Yağmur dinince sıvıya dönüşüp ölür, eşyaları öldüğü yere düşer (sahnesi 5. bölümde).
  - Durum sunucuda oyuncu verisinde, istemcide giysinin `Returned` işaretinde durur.
- **Son (5. bölüm, `Melting.pour` + `RemainsEntity` + `client.MeltView`):** Yalnız dalgıç olarak dönmüş oyuncuda (`Returned`); ötekiler eskisi gibi kırmızı sıvıya dönüşür. 9 saniye sürer, geri dönüşü yok.
  - Giysi içeriden suyla dolar, oyuncu titreyip diz çöker. 3. saniyede başlıktan su, iki göz ve dokuz diş boşalır; **bakış yere düşen göze geçer** (Claude'un eklemesi) ve oyuncu boş giysisinin yığılışını oradan izler. Sonra kararır, ölür.
  - Başlığını kendi açan ya da giysiyi çıkaran başsız giysiyle aynı sonu yaşar (`Returned.seal`).
  - Gözler, dişler ve boş giysi 5 dakika yerde kalır; gözler yakındaki oyuncuya döner, giysiye dokununca içinden su boşalır. Yağmur bitince suya dönüşen dalgıçlardan da göz ve diş dökülür (90 saniye, Claude'un eklemesi).
  - **Adını taşıyan dalgıç:** Böyle ölen oyuncular `BloodRain.Lost` listesinde saklanır. Sonraki ilk yağmura kesin, sonrakilere yarı yarıya, ikinci dalgada sakin dalgıç olarak gelir. Bakınca adı görünür; camında oyuncunun skini, göz çukurları boş (`BodyRenderer.eyeless`). Sözleri `diver.scpkorku.self.*` (eski kendisine) ve `friend.*` (başkalarına). Yanındayken ötekiler söz sırasını ona bırakır (`DiverEntity.say`), yoksa sesi kaynıyordu.
- **Komutlar:** `/scp1861 board` (doğrudan içeri), `/scp1861 depths` (su dünyası), `/scp1861 bell` (orada çanı hemen çaldırır), `/scp1861 return` (çana yetişmiş gibi dalgıç olarak dönüş; yakında büyük su ister), `/scp1861 leave` (eve; dalgıçsa insana çevirir), `/scp1861 start`, `/scp1861 stop`, `/scp1861 diver <calm|plead|force|dog|baby|self>` (`self`: senin adını taşıyan). Kapatmak için `/gamerule scp1861Rain false`.
- **Üretilen dosyalar:** Dokular `tools/scp1861_textures.py`, denizaltının içi ve boyut JSON'ları `tools/scp1861_interior.py` (ikisini de `generate_assets.py` çağırır), sesler `tools/GenerateScp1861Sounds.java`.
- **Ölüm ekranı dosyası:** Boğulunca açılır. Sonraki bölümlerdeki ölümler için de hasar türünün `message_id`'si `scpkorku.scp1861` (ya da `scpkorku.scp1861.<tür>`) olmalı.

## SCP-990 (Rüya Adam), bitti (kullanıcı denedi)
- **Kullanıcının kararları:** Amacı SCP'leri keşfettirmek (şimdilik yalnız SCP-3000). Uyuyan oyunculardan birinin rüyasına girer; her gece değil, 2-6 gecede bir. İpuçları **asla SCP'nin adını, özelliğini, yerini söylemez**, yalnız ima eder ("Size hipnoz lazım"). Ortam SCP sayfasındaki çizim gibi: tepedeki bank, aşağıda şehir, düşen füzeler. Oyuncu yalnız başını çevirir ve dinler. **Ses, SCP: Containment Breach'teki Cold War Man kaydının kendisidir** (kullanıcı verdi; `tools/scp990_recording.wav`). 990'ı başka sesle konuşturma. Kayıtta yalnız altı İngilizce söz var: bunların kelimelerinden yeni sözler kurulur. **Kayıtta olmayan sözleri 990 değil, arkadaki siyah karaltı söyler (kullanıcının fikri):** o konuşurken 990'la yer değiştirir, kaydın sesi gelince normale döner. Karaltının sesi, kullanıcının on aday arasından seçtiği 9 numaradır (Kokoro `bm_george`, `Scp990Shade` ile çatlak gırtlak sesine çevrilmiş). Gerçek seslendirenin sesi klonlanmaz. Konuşma İngilizce, altyazı iki dilde.
- **Akış (`scp990.Dreams`):** Gece sayacı `SavedData`'da (`scpkorku_scp990`); geceler hava karardıkça sayılır, dünyanın gün sayısından değil (`/time set` onu geri alır). Vakti gelince uyuyanlardan biri (uyku sayacı 50+) seçilir; uykuya gömülür, `scpkorku:scp990_dream` boyutuna geçer. Üç sahne: bankın arkasında ayakta (açılış sözleri), göz kırpışıyla yanında oturur (dört satırlık ipucu: ilk üçünü karaltı, sonuncusunu sana dönmüş olan 990 söyler), sonra uçurumun kenarında (kapanış; siren, şehrin ışıkları söner, parlama, son söz, şok dalgası). Çalar saatle yatağında uyanır, gece her zamanki gibi geçer. Rüyadayken çıkan, girişte yatağının başındadır. Kırmızı buz enfeksiyonu, SCP-575 karanlığı, dalgıçlık, dolu numune kabı ya da kanlı yağmur varsa rüya görülmez.
- **Sözler üst üste binmesin (kullanıcının bulduğu hata):** Akış gerçek zamandan hızlı ilerlemez (`Dreams.early`; takılan sunucu kaçırdığı tick'leri arka arkaya işler), istemci de önceki söz bitmeden yenisini başlatmaz (`DreamView.talking`). Kayıttan kesilen kelimelerin arasında `WORD` kadar soluk durur (`GenerateScp990Sounds`).
- İlk rüya hep `open1` + `scp3000_1` + `close1`. Sonra hiç anlatılmamış ipuçları sırayla; hepsi bitince sonuncu dışında rastgele.
- **Arkadaki karaltı:** Ormandaki yolda yüzsüz biri durur; bakıp başını çevirdikçe yaklaşır, en sonunda kaybolur. Zarar vermez.
- **Yer değiştirme (`Dreams.swap`, `DreamView.swapped`):** Varlıklar yerinde kalır, yalnız görünüşleri değişir. Görüntü 16 tick bozuk yayın gibi titrer (`scp990.swap` sesi); karaltı bankta sana dönüp konuşur, 990 onun yerinde sessizce durur, tepe kararır, uğultu pesleşir, altyazı soğuk griye döner. Dönüşte karaltı bir adım yakına gelir. Kimin söylediği `scp990_timing.json`'daki `shade` işaretinden okunur.
- **Manzara (`Overlook`, `DreamGenerator`):** Bütün bloklar yalnız konumdan hesaplanır; istemci sönecek pencereleri de buradan bilir. Manzara değişirse `Overlook.VERSION` artırılmalı (eski dünyalarda yeniden kurulsun). Blokların eşyası yok (`DreamBlock`).
- **İstemci:** `client.DreamView` (kilit, altyazı, ses, göz kapağı, uyanış), `client.DreamSky` (gök, füzeler, mantar bulutu, ışık), `client.DreamManModel/Renderer` (ağız, kaydın `scp990_timing.json`'daki hareketiyle oynar).
- **Yeni SCP için ipucu eklemek:** İki dil dosyasına `dream.scpkorku.<ad>_<n>.<satır>` (rüya başına 4 satır), `Dreams.SUBJECTS` listesine `<ad>_`, sonra `py tools/make_scp990_voice.py --java <java.exe> --tts <...> --kokoro <...>` (önce `GenerateScp990Sounds` derlenir; konuşturma programı ve ses paketi depoda yok, nereden ineceği betiğin başında). Satırı kendiliğinden karaltı söyler; 990 söyleyecekse (son satır) betikteki `SAY`'e kaydın kesimini yaz. Betik sesleri, süreleri ve `sounds.json`'daki `scp990.voice.*` girdilerini yazar (o girdiler dosyanın sonunda kalmalı).
- **Komutlar:** `/scp990 dream [scp3000_1..8]` (hemen), `/scp990 tonight` (bu gece uyuyan görür), `/scp990 next`. Kapatmak için `/gamerule scp990Dreams false`.
- **Üretilen dosyalar:** Dokular, modeller ve boyut JSON'ları `tools/scp990_assets.py`, öteki sesler `tools/GenerateScp990Sounds.java`.

## Öğrenilen tuzaklar
- Forge `setupOverlayRenderState` HUD çizmeden önce shader rengini beyaza sıfırlar. HUD öğesini boyamak için Pre olayını iptal et, hazırlığı kendin yap, rengi ondan sonra ayarla ve çizimi çağır (bkz. `ClientEvents`).
- Efekt tick'i (`applyEffectTick`) içinden başka efekt ekleme; aktif efekt listesi o sırada dolaşılıyor. Yavaşlatmayı attribute modifier ile yap.
- AreaEffectCloud'un efekt kopyalama davranışına güvenme; bulutu etiketle ve etkisini kendin uygula.
- Yol bulma, mob boyunu `floor(boy + 1)` blok sayar. Boyu tam 2,0 olan mob 2 blokluk kapıdan geçemez sayılır ve kapıya hiç gitmez; 2'den küçük ver (dalgıç 1,95).
- `customServerAiStep` ve goal'ler, `isImmobile()` doğruyken hiç çağrılmaz. Sendeleme gibi geri sayımları orada azaltma, mob sonsuza dek donar; `aiStep` içinde yap (bkz. `DiverEntity.serverTick`).
- `GuiGraphics.fill` saydamlığı (blend) kapatıp bırakır. Ardından yarı saydam doku çizilecekse blend'i yeniden aç, yoksa doku beneklenir (bkz. `SubmarineInside.renderWater`).
- Forge olay dinleyicileri paket + **kısa** sınıf adı + metot adı + olay ile ayırt edilir. Aynı pakette iki ayrı `X.Events` iç sınıfında aynı adlı metot olursa ikincisi sessizce birincisini çalıştırır. İç olay sınıflarına farklı ad ver (bkz. `SubmarineInside.InsideEvents`).
