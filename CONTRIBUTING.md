# Yeni SCP ekleme rehberi

- **`main`**: ana dal. Çalışan, denenmiş sürüm burada durur.
- **`yeni-scp`**: yeni SCP'lerin eklendiği dal. Değişiklikler burada yapılır, sonra pull request ile `main`'e birleştirilir.

## Nasıl başlanır?

1. Depoya yazma iznin varsa `yeni-scp` dalında çalış. İznin yoksa depoyu **Fork** ile kendi hesabına kopyala ve oradaki `yeni-scp` dalında çalış.
2. Başlamadan önce dalını `main` ile güncelle.
3. SCP'ni ekle, derle, oyunda dene.
4. `main` dalına pull request aç. GitHub modu birleşmiş haliyle derler; yeşil tik çıkınca birleştirilebilir.

JDK 17 gerekir. `scp-korku` klasöründe:

```
./gradlew build        # derler
./gradlew runClient    # test oyununu açar
```

Windows'ta `.\gradlew.bat` kullan.

## SCP nereye eklenir?

SCP'nin kendi kodunu **yeni bir pakete** koy: `com.scpkorku.scpXXX`. Yeni dosyalar kimsenin işiyle çakışmaz.

Ortak dosyalara yalnızca kendi satırlarını ekle, var olanları taşıma ya da yeniden biçimlendirme:

| Dosya | Ne eklenir |
|---|---|
| `ModRegistry.java` | `// ---- SCP-XXX ----` başlığı altında kayıtlar, sekmeye eşyalar |
| `client/ScpDossier.java` | `ALL` listesine bir satır (ölüm ekranındaki dosya) |
| `lang/tr_tr.json`, `lang/en_us.json` | adlar, mesajlar ve `dossier.scpkorku.scpXXX.*` metinleri |
| `tools/generate_assets.py` | doku ve JSON üretimi (üretilen dosyaları elle düzenleme) |
| `PHOTO_CREDITS.md`, `mods.toml` | fotoğraf ve SCP kaynakları |

Aynı anda iki kişi SCP eklerse bu ortak dosyalarda çakışma çıkabilir. Çözümü basittir: iki tarafın satırlarını da tut, JSON ve `List.of` içindeki virgüllere dikkat et.

## Hangi SCP?

Seçim ölçütleri [SCP_SECIM_KILAVUZU.md](SCP_SECIM_KILAVUZU.md) dosyasında.

## Kurallar

- SCP'lerin tedavisi yoktur.
- Vanilla dokuları ya da lisanssız görselleri koyma. SCP içerikleri CC BY-SA 3.0'dır; fotoğrafların lisansı da buna uygun olmalı.
