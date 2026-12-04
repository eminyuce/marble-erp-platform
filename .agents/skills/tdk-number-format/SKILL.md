---
name: tdk-number-format
description: >-
  TDK sayı yazımı. Ekran, Excel, CSV, PDF/yazdırma, e-posta ve diğer insan
  çıktılarında binlik nokta, ondalık virgül, yüzde işareti sayıdan önce ve
  ticari belgelerde bitişik tutar yazısı kullanılır. Yeni veya değişen sayı
  gösteriminde bu skill uygulanır.
---

# TDK sayı yazımı

Kaynak: TDK Yazım Kuralları, “Sayıların Yazılışı”, 23 Ocak 2019.
https://tdk.gov.tr/kategori/icerik/yazim-kurallari/

İnsan okur. JSON alanları, formun gönderdiği değer, SQL ve filtre karşılaştırması makine biçiminde kalır: ondalık nokta, binlik ayırıcı yok (`12500.50`).

## Rakam biçimi

Saat, para, ölçü ve istatistik rakamla yazılır.

- Dört veya daha çok basamak, sondan üçerli ve araya nokta: `4.567`, `1.250.000`. `999` noktasız kalır.
- Kesir virgülle ayrılır: `15,2`, `5,26`. Para kuruşu iki hane tutar: `1.500,00`.
- Yüzde ve binde işareti sayıdan hemen önce, boşluksuz: `%25`, `‰50`. `25%` ve `% 25` yazılmaz. Negatif oran `%-1,25`.
- Sıra sayısı ekle yazılıyorsa nokta konmaz: `8'inci`. `8.'inci` yazılmaz.
- Üleştirme sayıları yazıyla: `ikişer`, `dokuzar`. `2'şer` yazılmaz.
- Zorunluluk yoksa cümle rakamla başlamaz. Kod, saat ve ölçü alanı bu kuralın dışındadır.
- CSS `width: 25%` bir stil değeridir; yüzde işaretinin yeri değişmez.

Tek kapı: `com.ozerler.marble.util.TurkishNumbers`.

- `quantity` ölçü ve adet
- `money` kuruşlu para
- `percent` `%` öneki
- `integer` tam sayılar
- `commercial` ve `moneyWords` fatura, çek ve senet

Liste hücreleri `GridTexts.money` ve `GridTexts.quantity` üzerinden gider. Yeni ekranda `BigDecimal.toString()`, `toPlainString()`, `toFixed` veya `String.format("%.2f")` ile tutar gösterme.

## Ticari belge

Fatura, çek ve senette tutar hem rakam hem bitişik yazıdır:

`650,35 (altıyüzelliTL,otuzbeşkr.)`

Yazıdaki sözcükler ayrı yazılmaz. `altı yüz elli` bu belgelerde yanlıştır.

## Çıktılar

Excel, CSV, yazdırma/PDF ve e-posta aynı biçimi kullanır. Sunucu raporları `TurkishNumbers` ile metin yazar. Tabulator indirmesi `turkishExportColumns` ile ekranda görünen metni alır. Yazdırma, ekrandaki metnin kopyasıdır; ayrı bir sayı biçimi yoktur.

Formdaki gizli alan ve `input` değeri noktalı kalır. Kullanıcının gördüğü etiket `formatTurkishNumber` ile yazılır.
