# Screen Time 1.2 — Değişiklik ve Düzeltme Raporu

Sürüm: **1.2** (versionCode 3) · İmzalı release APK: `release/ScreenTime-1.2.apk`
(APK Signature Scheme v2, sertifika `CN=MCTech ScreenTime, O=MCTech, C=TR`, SHA-256 `8a7fce31…a55943b`)

Doğrulama: derleme başarılı, **23/23 birim testi geçti** (7'si bu sürümde eklendi, `Release12Test`), lint'te hata yok.
Cihaz/emülatör bağlı olmadığı için telefonda elle test yapılmadı; Android'e bağlı kısımlar (erişilebilirlik
servisi, sensörler, Hızlı Ayarlar) kod incelemesiyle doğrulandı.

---

## 1. İstenen değişiklikler

### Zorluklar
| # | İstek | Yapılan |
|---|-------|---------|
| 1 | Adım sayma donanıma dönsün | Yürüyüş zorluğu artık telefonun **donanım adım sensörünü** kullanıyor (önce *step detector*, yoksa *step counter*). Bu, jiroskop değil telefondaki adım sayar çipidir. Android 10+ için "Fiziksel aktivite" izni ekleniyor ve zorluk ekranında isteniyor. Adım sensörü olmayan telefonlarda eski ivmeölçer yöntemi yedek olarak çalışıyor. — `WalkChallenge.kt`, `AndroidManifest.xml` |
| 8 | Yeni zorluk: Bekleme | **Bekleme** zorluğu eklendi. Süre kullanıcı tarafından seçiliyor (en az **2 dk**, en fazla 120 dk). Geri sayım ekranda bitmeli; ekrandan çıkmak zorluğu iptal ediyor. Ek süre kademesi açıksa süre de katlanıyor. Kısaltmak/kapatmak "gevşetme" sayılıyor. — `WaitChallenge.kt`, `ChallengeEditor.kt`, `Models.kt` |
| 9 | Matematik penceresinden başka uygulamaya geçilemesin | Üç katman: (a) Uygulama içindeki zorluk penceresi de artık uygulamadan çıkınca **iptal oluyor** (engel ekranındaki zorluk zaten böyleydi). (b) **Bölünmüş ekran kapatıldı** (`resizeableActivity=false`). (c) Pencere odağı kaybolursa (yüzen hesap makinesi, bildirim paneli) soru **gizleniyor** ve dönüşte **yeni soru** geliyor. Not: Android, bir uygulamanın Ana ekran/Son uygulamalar tuşunu tamamen kilitlemesine izin vermez; bu yüzden "engelleme" çıkışı anlamsız kılarak yapıldı. — `MathChallenge.kt`, `AppRoot.kt`, `AndroidManifest.xml` |
| 10 | Metin penceresinde öneri şeridi kapansın | Metin kutusu artık klavyeye **parola tipi** olarak bildiriliyor (yazı görünür kalıyor). Bu tipte klavyeler öneri şeridini, kaydırarak yazmayı ve otomatik doldurmayı kapatıyor. Bazı klavyeler bu modda Türkçe harf göstermeyebileceği için karşılaştırma ı/i, ş/s, ğ/g, ü/u, ö/o, ç/c farkını yok sayıyor. — `TextChallenge.kt` |

### Limit düzenleme ekranı
| # | İstek | Yapılan |
|---|-------|---------|
| 2–3 | Kaydet geri gelsin (sağ altta ✓ yuvarlak buton) | Değişiklikler artık **taslak**; sağ altta **✓ yuvarlak Kaydet** butonu var. Kaydetmeden geri çıkmak "Değişiklikler kaydedilmesin mi?" diye soruyor. Yazılmakta olan sayı da kaydetmeden önce alınıyor. — `RuleEditorScreen.kt` |
| 4 | Artırınca zorluk sor, azaltınca sorma | Kaydet'e basınca yalnızca **gevşetme** varsa uygulamanın mevcut zorluğu soruluyor: günlük/haftalık süre artışı, açılış limiti artışı, **yasak sürenin azalması** (onayladığın gibi), **izin verilen gün sayısının artması** (yasak günün kaldırılması), limitin kapatılması/silinmesi, zorluğun zayıflatılması. Sıkılaştırmalar zorluk sorulmadan kaydediliyor. |
| 5 | Yeni uygulamada zorluklar kapalı gelsin + uyarı | Yeni eklenen uygulamada **hiçbir zorluk açık değil**. Zorluk seçmeden Kaydet'e basınca **"Hiçbir zorluk eklemediniz. Emin misiniz?"** uyarısı çıkıyor. Zorluğu olmayan bir limiti gevşetmek/silmek artık zorluk sormuyor. |

### Katı mod
| # | İstek | Yapılan |
|---|-------|---------|
| 7 | Sadece uygulama bilgisi ve kaldırma penceresi engellensin; varsayılan açık; varsayılan zorluk 2 uzun metin | Katı mod artık yalnızca Screen Time'ın **uygulama bilgisi sayfasını** (durmaya zorla / kaldır) ve **kaldırma penceresini** engelliyor. Erişilebilirlik, kullanım erişimi, pil, bildirim, tarih-saat sayfaları **açık**. Yeni kurulumda katı mod **varsayılan açık**, koruma zorluğu varsayılanı **2 adet uzun metin yazma**. Ayar metinleri buna göre güncellendi. — `ProtectionDetector.kt`, `Models.kt`, `strings.xml` |

> Mevcut kurulumlarda kayıtlı ayarlar korunur: katı mod ve koruma zorluğu, kullanıcı daha önce ne seçtiyse öyle kalır. Varsayılanlar yeni kurulumlara uygulanır.
>
> Not: Tarih-saat sayfası artık korunmadığı için saat elle değiştirilerek limitler atlatılabilir. Bu senin isteğin doğrultusunda bilerek bırakıldı.

### Ayarlar ve istatistik
| # | İstek | Yapılan |
|---|-------|---------|
| 6 | İstatistik ekranının altında "Ekran süresine dahil etme" | Uygulama istatistik ekranının en altına **"Ekran süresine dahil etme"** onay kutusu eklendi. İşaretlenen uygulama toplam ekran süresinden, günlük grafiklerden, önceki dönem karşılaştırmasından, açılış toplamından, ana sayfadaki "bugün" toplamından ve haftalık özetten çıkarılıyor. Uygulama listesinde "dahil değil" etiketiyle en altta kalıyor (tekrar dahil edilebilsin diye). Limitleri yine geçerli. Saatlik grafik ve ısı haritası için geçmiş günlerin saatlik verisi uygulama bazında tutulmadığından, bu ikisi işaretlendiği günden itibaren etkilenir. — `AppStatsScreen.kt`, `StatsLoader.kt`, `Database.kt`, `HomeScreen.kt`, `DailyWorker.kt` |
| 11 | "Ana ekrandan gizle" Hızlı Ayarlar kutucuğunu otomatik ekliyor mu? | **Eklemiyordu**; ayrı bir buton gerekiyordu. Artık anahtar açılınca kutucuk yoksa sistemden **otomatik eklenmesi isteniyor** ve kutucuk eklenince simge gizleniyor (kutucuk eklenmezse simge gizlenmez). Bu sistem isteği **Android 13+** ile mümkün; daha eski sürümlerde kutucuğu elle ekleme talimatı gösteriliyor. — `SettingsScreen.kt` |

---

## 2. Düzeltilen hatalar (yüksek → düşük)

### Güvenlik / koruma açıkları
| Öncelik | Hata | Düzeltme |
|---------|------|----------|
| 🔴 Yüksek | **Yedek içe aktarma korumayı tamamen aşıyordu.** Eski ya da elle düzenlenmiş bir JSON, katı mod açıkken bile kuralları silebiliyor, katı modu kapatabiliyor, koruma zorluğunu zayıflatabiliyordu. | İçe aktarma artık önce dosyayı okuyup **gevşetme olup olmadığını** hesaplıyor (ayarlar, mevcut her kural, silinecek barkodlar). Gevşetme varsa **koruma zorluğu** soruluyor. — `BackupManager.kt`, `SettingsScreen.kt` |
| 🟠 Orta | **PiP / yüzen pencere ile açılış limiti aşılabiliyordu.** Engellenen uygulamanın kalan penceresi öne getirilince açılış limiti uygulanmıyordu. | Kalan pencerenin öne gelmesi artık yeni açılış olarak değerlendiriliyor. — `GuardService.kt` |
| 🟠 Orta | **Gece yarısından önce açılıp kapatılmayan uygulamanın süresi 0 sayılıyordu.** Ekran açık kaldıkça süre limiti işlemiyordu. | Servis uygulamanın öne geldiği anı tutuyor. Bugün için kullanım olayı yoksa gece yarısından bu yana geçen süre ekleniyor. — `GuardService.kt` |

### Sayım / zamanlama hataları
| Öncelik | Hata | Düzeltme |
|---------|------|----------|
| 🔴 Yüksek | **Ekran açılınca bir açılış iki kez sayılıyordu.** SCREEN_ON + USER_PRESENT (veya önce gelen pencere olayı) aynı uygulamayı iki kez "yeni açılış" yapıyordu; açılış limiti iki kat hızlı doluyordu. | Uygulama zaten öndeyse ekran açılış olayı tekrar giriş yapmıyor. — `GuardService.kt` |
| 🟠 Orta | **Gece yarısını geçen yasak saat ek süresi kayboluyordu.** Örneğin 23:55'te alınan 10 dakika, 00:00'da sıfırlanıp uygulama hemen engelleniyordu. | Dünkü ek süre bitiş zamanı bugüne taşınıyor; yeni ek süre de bunun üzerine ekleniyor. — `GuardRepository.kt` |

### Kural / ayar mantığı hataları
| Öncelik | Hata | Düzeltme |
|---------|------|----------|
| 🟠 Orta | **Yasak saat aralıkları birleşince gün kayıyordu.** Tüm günler seçili değilken 00–07 ve 22–24 ayrı çizilince 22–07 oluyordu; Pazartesi sabahı yasağı Salı'ya kayıyordu ve aralık eklemek "gevşetme" sayılıp zorluk soruyordu. | Tüm günler seçili değilse aralıklar iki günlük zaman çizgisinde birleştiriliyor, hiçbir aralık başka güne kaymıyor. Tüm günler seçiliyken davranış aynı. Testlerle doğrulandı. — `Models.kt`, `RuleEditorScreen.kt` |
| 🟠 Orta | **Ayarlarda sıkılaştırma yaparken zorluk çıkabiliyordu.** Sayı kutusu ara değeri kaydettiği için 10→5 düşürürken 1→5 "artış" sayılıyordu. | Ayarlar artık ekran açıldığındaki değerle karşılaştırılıyor; ara değerler zorluk tetiklemiyor. — `SettingsScreen.kt` |

### Düşük öncelikli hatalar
| Öncelik | Hata | Düzeltme |
|---------|------|----------|
| 🟡 Düşük | **Aynı yedeği tekrar yüklemek olay kayıtlarını çoğaltıyordu.** Bugünün açılış kayıtları ikiye katlanıp açılış limitini erken dolduruyordu; istatistikler de ikiye katlanıyordu. | İçe aktarmada zaten var olan olaylar (zaman, tür, uygulama, değer aynı) atlanıyor. — `BackupManager.kt` |
| 🟡 Düşük | **Süre engelinden sonra ek süre almak bir açılış hakkı yiyordu.** | Kullanım sırasında süre/yasak saat yüzünden engellenen uygulamaya 30 dk içinde geri dönmek aynı oturumun devamı sayılıyor. Kapıda engellenen açılış ve açılış limiti engelleri eskisi gibi sayılıyor. — `GuardService.kt` |
| 🟡 Düşük | **Zor matematikte eksi cevap çıkabiliyordu**, bazı klavyelerde "-" yazılamıyordu. | Büyük çarpım her zaman önce yazılıyor; cevaplar hiçbir zorlukta negatif olmuyor (60.000 soruyla test edildi). — `MathChallenge.kt` |
| 🟡 Düşük | **Ekran döndürülünce zorluk içindeki ilerleme sıfırlanıyordu.** Uygulama içi zorluk penceresi tamamen kayboluyordu. | Döndürme artık iki ekranı da yeniden oluşturmuyor; çözülen sorular, yazılan metin, adımlar ve geri sayım korunuyor. — `AndroidManifest.xml` |
| 🟡 Düşük | **Kamera (ve fiziksel aktivite) izni kalıcı reddedilince adım tamamlanamıyordu.** | İzin reddedilince Ayarlar'daki yol gösteriliyor ve "Gizlilik ayarlarını aç" butonu çıkıyor. Bu yol İzin yöneticisi üzerinden gidiyor, çünkü uygulama bilgisi sayfası katı modda engelli. Uygulamaya dönünce izin yeniden kontrol ediliyor. — `PermissionHelp.kt`, `BarcodeScanner.kt`, `WalkChallenge.kt` |
| 🟡 Düşük | **Ek süre günlük sınırı sadece engel ekranındaki butonda kontrol ediliyordu.** | Zorluk ekranı hem açılırken hem çözülünce sınırı kendisi de kontrol ediyor. Hak bittiyse zorluk başlatılmıyor ve ek süre verilmiyor. — `ChallengeActivity.kt` |

---

## 3. Bilinmesi gerekenler
- **Lint uyarısı (bilerek):** `resizeableActivity=false` bölünmüş ekranı kapatıyor; madde 9 için gerekli.
- **Yeni izin:** `ACTIVITY_RECOGNITION` (fiziksel aktivite). Yürüyüş zorluğu ilk açıldığında soruluyor.
- **Katı mod varsayılan açık:** Yeni kurulumda kural olmasa bile, gevşeten ayar değişiklikleri (ör. ek süreyi artırmak) koruma zorluğunu, yani 2 uzun metni ister.
