# Termin Tracker v2.1.6 Yol Haritası

**Hedef:** Tüm randevu türleri (sağlık + behörde) için boş slot bulma ve en yakın müsait randevuyu bildirme sistemi.

**Kriterler:**
- ✅ Makul sıklıkta kontrol (rate limiting)
- ✅ En yakın müsait randevuyu bulma
- ✅ Çoklu kaynak entegrasyonu
- ✅ Akıllı bildirim sistemi

---

## 📋 Sprint Planı

### Sprint 1: Playwright Scraper Altyapısı (Gün 1-3)

#### 1.1 Playwright Scraper İyileştirme
**Dosyalar:** `PlaywrightDoctolibScraper.kt`

- [ ] **Rate Limiting**
  - Her kaynak için minimum bekleme süresi (Doctolib: 5s, Service Portal: 10s)
  - IP ban koruması (random user agent rotation)
  - Exponential backoff retry (3 deneme)

- [ ] **Gelişmiş Seçici Stratejisi**
  - CSS Selector fallback sistemi (3+ alternatif)
  - XPath desteği ekleme
  - Text-based element bulma

- [ ] **Hata Yönetimi**
  - Sayfa yüklenememe durumları
  - CAPTCHA algılama
  - Session timeout handling

#### 1.2 Yeni Scraper: Berlin Service Portal
**Dosya:** `BerlinServicePortalScraper.kt` (yeniden yazılacak)

- [ ] Playwright entegrasyonu
- [ ] service.berlin.de ana sayfa navigasyonu
- [ ] Kategori seçimi (KVR, Bürgeramt, Ausländerbehörde)
- [ ] Tarih aralığı seçimi
- [ ] Boş slot tespiti
- [ ] Randevu detayı çekme (tarih, saat, lokasyon)

**Teknik Detaylar:**
```kotlin
// Hedef URL pattern
// https://service.berlin.de/terminvereinbarung/termin/tag.php?termin=1&dienstleisterlist=122210,122217&anliegen[]=120686

// Adımlar:
1. Ana sayfaya git
2. Kategori seç (dropdown)
3. Standort seç (Berlin bölgesi)
4. Tarih aralığı belirle
5. "Termin suchen" butonuna tıkla
6. Sonuçları parse et
```

### Sprint 2: Akıllı Arama ve Sıralama (Gün 4-5)

#### 2.1 En Yakın Randevu Algoritması
**Yeni Dosya:** `AppointmentFinder.kt`

- [ ] Çoklu kaynak sonuçlarını birleştirme
- [ ] Tarihe göre sıralama (en yakın ilk)
- [ ] Konum bazlı filtreleme (mesafe hesaplama)
- [ ] Öncelik skoru hesaplama:
  ```
  Skor = (Tarih yakınlığı * 0.5) + (Konum yakınlığı * 0.3) + (Kaynak güvenilirliği * 0.2)
  ```

#### 2.2 Akıllı Bildirim Sistemi
**Dosya:** `SmartNotificationService.kt`

- [ ] Sadece en iyi sonucu bildir (tek bildirim)
- [ ] Daha iyi slot bulunursa güncelleme bildirimi
- [ ] Kullanıcı tercihleri (sadece X gün içindeki randevular)
- [ ] Bildirim spam koruması (aynı slot için tekrar bildirim engelleme)

### Sprint 3: Offline Veri Tabanı Genişletme (Gün 6-7)

#### 3.1 Yeni Kategoriler için Offline Veri
**Dosyalar:** `resources/offline_data/`

- [ ] `berlin_hno_doctors.json` - Kulak Burun Boğaz uzmanları
- [ ] `berlin_nuklear_doctors.json` - Nuklearmedizin merkezleri
- [ ] `berlin_zahnarzt.json` - Diş hekimleri
- [ ] `berlin_hausarzt.json` - Aile hekimleri

**Veri Yapısı:**
```json
{
  "doctors": [
    {
      "id": "dr-001",
      "name": "Dr. med. Mustermann",
      "specialty": "HNO",
      "address": "Musterstraße 1, 10115 Berlin",
      "phone": "+49 30 12345678",
      "email": "info@praxis.de",
      "website": "https://praxis.de",
      "rating": 4.5,
      "reviewCount": 120,
      "insurance": ["public", "private"],
      "languages": ["de", "en", "tr"],
      "nextAvailable": "2026-05-15",
      "location": {
        "lat": 52.5200,
        "lng": 13.4050
      }
    }
  ]
}
```

#### 3.2 Offline Scraper Entegrasyonu
**Dosya:** `OfflineDataScraper.kt` (genişletilecek)

- [ ] Tüm kategoriler için destek
- [ ] Konum bazlı filtreleme (en yakın 10 sonuç)
- [ ] Dinamik JSON yükleme (kategoriye göre)

### Sprint 4: Scheduler ve Kontrol Optimizasyonu (Gün 8-9)

#### 4.1 Gelişmiş Scheduler
**Dosya:** `AppointmentSearchScheduler.kt` (iyileştirilecek)

- [ ] Kategori bazlı kontrol sıklığı:
  - Sağlık (Doctolib): 15 dakika
  - Behörde (Service Portal): 30 dakika
  - Offline veri: 60 dakika (cache)

- [ ] Adaptif kontrol sıklığı:
  - Yoğun saatlerde: Daha sık kontrol
  - Gece saatlerinde: Daha seyrek kontrol
  - Hafta sonu farklı strateji

#### 4.2 Cache Sistemi
**Yeni Dosya:** `SearchResultCache.kt`

- [ ] Sonuçları cache'leme (5 dakika)
  - Aynı arama için API çağrısını önleme
- [ ] Cache invalidation stratejisi
- [ ] Memory + Disk cache

### Sprint 5: UI İyileştirmeleri (Gün 10-11)

#### 5.1 Arama Sonuçları Ekranı
**Dosyalar:** `desktop/src/main/kotlin/ui/`

- [ ] Sonuçları sıralı liste (en yakın ilk)
- [ ] Harita entegrasyonu (lokasyon gösterimi)
- [ ] Filtreleme (tarih aralığı, mesafe)
- [ ] Randevu detay kartı
- [ ] "Şimdi Ara" butonu (Playwright ile canlı arama)

#### 5.2 Bildirim Geçmişi
- [ ] Son bildirimleri listeleme
- [ ] "Daha İyi Slot Bulundu" bildirimleri
- [ ] Bildirim durumu takibi

### Sprint 6: Test ve Optimizasyon (Gün 12-14)

#### 6.1 Entegrasyon Testleri
- [ ] Playwright testleri (gerçek siteler)
- [ ] Mock testleri (offline)
- [ ] Rate limiting testleri
- [ ] Bildirim sistemi testleri

#### 6.2 Performans Optimizasyonu
- [ ] Concurrent arama (async/parallel)
- [ ] Memory kullanımı optimizasyonu
- [ ] Build boyutu optimizasyonu

---

## 🎯 Başarı Kriterleri

| Kriter | Hedef | Ölçüm |
|--------|-------|-------|
| Slot bulma süresi | < 60 saniye | Ortalama arama süresi |
| Bildirim gecikmesi | < 5 dakika | Kontrol aralığı + işlem süresi |
| False positive oranı | < 5% | Yanlış bildirim / Toplam bildirim |
| Uptime | > 95% | Başarılı arama / Toplam arama |
| Rate limit uyumu | 100% | Ban yeme sayısı = 0 |

---

## 📁 Yeni Dosya Yapısı

```
java/common/src/main/kotlin/
├── scraper/
│   ├── PlaywrightDoctolibScraper.kt (iyileştirilmiş)
│   ├── BerlinServicePortalScraper.kt (yeniden yazılacak)
│   ├── OfflineDataScraper.kt (genişletilmiş)
│   └── AppointmentFinder.kt (yeni)
├── scheduler/
│   ├── AppointmentSearchScheduler.kt (iyileştirilmiş)
│   └── SearchResultCache.kt (yeni)
├── notification/
│   └── SmartNotificationService.kt (yeni)
└── utils/
    └── RateLimiter.kt (yeni)

resources/offline_data/
├── berlin_mrt_doctors.json (mevcut)
├── berlin_hno_doctors.json (yeni)
├── berlin_nuklear_doctors.json (yeni)
├── berlin_zahnarzt.json (yeni)
└── berlin_hausarzt.json (yeni)
```

---

## ⚠️ Riskler ve Çözümler

| Risk | Olasılık | Etki | Çözüm |
|------|----------|------|-------|
| IP Ban (Doctolib) | Orta | Yüksek | Proxy rotasyonu, rate limiting |
| Service Portal değişikliği | Düşük | Yüksek | Selector fallback, monitoring |
| Playwright performans | Orta | Orta | Headless optimizasyonu, timeout |
| Veri güncelliği | Yüksek | Orta | Düzenli veri yenileme (aylık) |

---

## 🚀 Başlangıç Adımları

1. **Bugün:** Playwright scraper iyileştirmelerine başla
2. **Yarın:** Berlin Service Portal scraper geliştirme
3. **Bu Hafta:** Temel akışı tamamla (arama → bulma → bildirim)
4. **Sonraki:** Offline veri genişletme ve UI iyileştirmeleri

---

**Tahmini Tamamlanma:** 14 gün (2 hafta)

**Öncelik:** Berlin Service Portal > Doctolib iyileştirmeleri > Offline veri > UI
