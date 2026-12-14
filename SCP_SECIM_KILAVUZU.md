# Yeni SCP seçme kılavuzu

Moda hangi SCP'nin ekleneceğini seçerken bu ölçütlere bakılır. Sıra önemlidir: üstteki ölçüt alttakinden önce gelir. Kodun nereye yazılacağı [CONTRIBUTING.md](CONTRIBUTING.md) dosyasında anlatılıyor.

## 1. Oyuna SCP'nin kendisi dışında fazla şey eklenmez

En öncelikli kural budur. Eklenen şey SCP'nin kendisi ve onunla ilgili birkaç küçük şeydir.

- Containment vanilla bloklarla kurulabilmeli: taş, beton, demir, cam, su, buz, yün, kapı, ışık ya da karanlık.
- Modlu eşya gerekiyorsa en fazla bir iki küçük eşya olur. SCP-575'teki Kalsiyum Sıvası buna örnektir.
- Kanondaki containment hoparlör, CD çalar, güç kaynağı, bilgisayar ya da izleme yazılımı gibi bir düzenek yığınına dayanıyorsa o SCP seçilmez. Örnek: SCP-2167 (amfi, dört hoparlör, CD çalar, güç kaynağı) bu yüzden elendi.

## 2. Önce atmosfer

- Asıl hedef, oyuncuda "şu an kötü bir şeyler oluyor" hissini uyandırmak.
- Korkuyu bir karakter modeli taşımamalı. Model olabilir, ama ses, ortam, iz ve belirsizlik daha önemli. Yaratık şart da değil; ortamın kendisi de korkutucu olabilir.
- SCP-575 bu yaklaşımın örneği: ortada bir varlık yok, ama ayak sesleri, sönen ışıklar ve kemik kalıntıları var.

## 3. Niş olsun, popüler olmasın

- Herkesin bildiği SCP'lerden uzak durulur. Örnek: SCP-087 ve SCP-3008 bu yüzden elendi.
- Ölçü wiki puanıdır. Puan +100 ile yaklaşık +350 arasında olmalı.
  - +100'ün altındaki sayfalar az okunmuştur ve çoğu zaman containment kısmı zayıftır.
  - Çok yüksek puanlılar (ör. SCP-2935, +2492) artık niş değildir.
- Arama ipucu: wiki'nin etiket sayfaları (`scp-hub/tag/...`) en yeniden eskiye sıralıdır ve yeni sayfaların puanı düşüktür. Aralıktaki adaylar listenin derin sayfalarında bulunur (ör. `/p/30`).

## 4. Containment bir görev zincirine dönüşebilmeli

Modda bir containment görev ağacı var, o yüzden:

- Sınıf Safe ya da Euclid olmalı.
- Containment prosedürü orta zorlukta ve somut adımlardan oluşmalı: bir hücre ya da oda kurmak, besleme, bir zaman çizelgesi, giriş kuralları, testler. Her adım bir göreve dönüşebilmeli.
- Kanonda prosedür yalnızca "bölgeyi çitle çevir, devriye gez" ya da "internette izle" ise oyunda kurulacak bir şey kalmaz.

## 5. Kanon oyuna aktarılabilmeli

- SCP'nin asıl fikri Minecraft'ta oynanabilir bir kurala dönüşebilmeli.
- Yalnızca zihinde olan kavramlar (bilişsel tehlike, "alaycı ruh hali" gibi) oyuna zor aktarılır. Örnek: SCP-3638, diğer ölçütlerin hepsinden geçtiği halde bu yüzden elendi.

## 6. Containment kırılınca sonuç gerçekten tehlikeli olmalı

- Containment ihmal edildiğinde olan şey, oyuncuyu tedirgin edecek kadar tehlikeli hissettirmeli. Yoksa görev zincirinin bir anlamı kalmaz.
- Örnek: SCP-9099'da kırılma hücrelerin açılmasıydı ve yeterince tehlikeli hissettirmediği için elendi.

## 7. Tercih edilenler

- **Öğrenilebilir kurallar ve bir karşı hamle.** Oyuncu kuralı keşfedip kullanabilmeli. SCP-575'te ışık tutmak saldırıyı durdurur, gün ışığına çıkmak avı bitirir, kalsiyum kapanı karanlığı yakalar.
- **Pasif olmasın.** Tehdit gerçek olmalı.
- **Ses ağırlıklı olsun.** Oyuncu olanları çoğunlukla duyarak anlamalı.

## 8. İçerik ve lisans

- Cinsel içerik, istismar ya da intihar konu edilen SCP'ler seçilmez.
- SCP içerikleri CC BY-SA 3.0'dır. Kaynak sayfa ve yazarı `PHOTO_CREDITS.md` ile `mods.toml` dosyalarında belirtilir. Fotoğraf ve seslerin lisansı da buna uygun olmalı.
- Seçmeden önce wiki sayfası sonuna kadar okunur. Uzun sayfaların sonunda günlükler ya da gizli bölümler olabilir ve bunlar SCP'yi değiştirebilir.

## Kısa kontrol listesi

- [ ] Containment vanilla bloklarla ya da en fazla bir iki küçük eşyayla kuruluyor mu?
- [ ] Korkuyu model değil atmosfer mi taşıyor?
- [ ] Puan +100 ile yaklaşık +350 arasında mı?
- [ ] Safe ya da Euclid mi, ve prosedür görev adımlarına bölünebiliyor mu?
- [ ] Asıl fikir oyunda oynanabilir bir kurala dönüşüyor mu?
- [ ] Containment kırılınca sonuç gerçekten tehlikeli mi?
- [ ] İçerik ve lisans uygun mu, sayfa sonuna kadar okundu mu?
