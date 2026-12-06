# `marble-erp-platform` Üretim Dağıtım (Deployment) ve Güvenlik Değerlendirmesi

Bu doküman, `guvenulu/marble-erp-platform` deposundaki uygulama içi dağıtım ("Yeni Gelişmeleri Sahaya Taşı") mimarisinin güvenlik analizini, `/var/run/docker.sock` bağımlılığının kaldırılmasını ve host `systemd.path` tabanlı soketsiz mimariye geçiş adımlarını özetler.

---

## 1. Önceki Mimarinin Risk Özeti

Uygulama konteyneri `USER 1001:1001` kimliğiyle başlasa da önceki yapıda:

1. `/var/run/docker.sock` konteynere okuma/yazma izniyle bağlanıyordu (`DOCKER_GID=999`).
2. Çalışma zamanı imajı (`Dockerfile`) içinde statik `docker` ve `docker-compose` CLI ikilileri ile rollout betikleri bulunuyordu.
3. `scripts/docker-entrypoint.sh` açılışta TOTP anahtarı üretmek için soket üzerinden root Alpine yardımcı konteyneri başlatıyordu.
4. Uygulama konteyner içi ayrıcalıklı port `81` üzerinde dinliyordu (`< 1024`).

Bu kombinasyon, uygulama katmanında oluşabilecek bir RCE zafiyetinde konteyner izolasyonunu aşarak sunucuda doğrudan `root` yetkisi elde edilmesine yol açabiliyordu.

---

## 2. Soketsiz Hedef Mimari

| Katman | Sorumluluk | Güvenlik Kazanımı |
| :--- | :--- | :--- |
| **Uygulama Konteyneri (`marble-erp`)** | `UID 1001:1001`, `cap_drop: [ALL]`, `no-new-privileges:true`, iç port `8080` (`${APP_PORT:-81}:8080`). `docker.sock` ve `docker` CLI **yoktur**. | Düğmeye basıldığında yalnızca `/deploy-trigger/deploy.req` dosyası yazar ve `/opt/marble-erp/logs` dizinini `:ro` okur. Host'a kaçış ve secret okuma yolu kapanır. |
| **Host `systemd` Güncelleyici (`ops/systemd/`)** | `marble-erp-updater.path` -> `marble-erp-updater.service` -> `/usr/local/sbin/marble-erp-host-rollout`. | `ensure_secrets.sh` ön kontrolünü host'ta yapar, `docker compose pull/up --no-deps app` çalıştırır, `/health/` doğrular, hata durumunda önceki digest/imaja otomatik rollback yapar. |
| **Gizli Dosyalar (`secrets:`)** | `totp_encryption_key` dahil tüm gizli dosyalar `/run/secrets/*` üzerinden salt-okunur bağlanır. | Açılış betiği (`docker-entrypoint.sh`) sokete veya yardımcı konteynere ihtiyaç duymaz. |
| **CI Hattı (`.github/workflows/docker-publish.yml`)** | İmaj Docker Hub'a itilmeden önce `aquasecurity/trivy-action` ile taranır. | `CRITICAL` / `HIGH` (düzeltmesi mevcut) CVE içeren imajların yayına çıkması engellenir. |

---

## 3. Kesintisiz Geçiş Sırası (Sunucu + Git)

> [!CAUTION]
> **Sıralama kritiktir:** Bu PR `main` dalına alınıp yeni imaj Docker Hub `:latest` üzerine yazılmadan **önce** sunucuda `ops/systemd/install-host-updater.sh` çalıştırılmalıdır. Aksi halde yeni soketsiz konteyneri karşılayacak host `systemd.path` dinleyicisi ve `totp_encryption_key.txt` secret dosyası hazır olmaz.

1. **SSH ile sunucuya bağlan ve host güncelleyiciyi kur:**
   ```bash
   sudo ./ops/systemd/install-host-updater.sh
   ```
2. **Host dinleyiciyi ve secret dosyalarını doğrula:**
   ```bash
   systemctl status marble-erp-updater.path
   ls -la /opt/marble-erp/secrets /opt/marble-erp/deploy-trigger
   touch /opt/marble-erp/deploy-trigger/deploy.req
   journalctl -u marble-erp-updater.service -f
   ```
3. **PR'ı `main` dalına merge et** ve GitHub Actions `Publish Docker image` iş akışının (Trivy taraması dahil) yeşil tamamlandığını doğrula.
4. **Sunucuda yeni `docker-compose.prod.yml` ile geçişi tamamla:**
   ```bash
   cp docker-compose.prod.yml /opt/marble-erp/docker-compose.prod.yml
   touch /opt/marble-erp/deploy-trigger/deploy.req
   journalctl -u marble-erp-updater.service -f
   ```
5. **Soketin kalktığını ve uygulamanın sağlıklı olduğunu doğrula:**
   ```bash
   docker inspect marble-erp | grep -i docker.sock   # boş dönmelidir
   curl -fsS http://127.0.0.1:81/health/
   ```
