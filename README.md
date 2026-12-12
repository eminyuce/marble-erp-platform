# Özerler Mermer ERP Platform

Enterprise resource planning for a natural-stone company: quarry blocks, factory and workshop production, construction-site work, sales, purchasing, customer and supplier accounts, checks, and cost.

[![Java](https://img.shields.io/badge/Java-25-orange.svg)](https://openjdk.org/projects/jdk/25/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Database](https://img.shields.io/badge/Database-PostgreSQL%2016-336791.svg)](https://www.postgresql.org/)
[![Storage](https://img.shields.io/badge/Storage-RustFS%20(S3)-orange.svg)](https://rustfs.com/)

The application is Spring Boot 4.2, Java 25, Thymeleaf, Tailwind CSS, HTMX, and Alpine. PostgreSQL 16 holds the data. RustFS holds files in the private bucket `erp-files`. Hibernate uses `ddl-auto: validate`. Schema changes are new Flyway scripts only. An applied script is never edited.

User-visible screens are Turkish. Amounts and dates shown to people use Turkish grouping. Posted form values stay in machine format.

## Quality gate

AI coding agents must successfully complete verification before committing and pushing source code to GitHub.

```bash
./mvnw -B -ntp clean verify
```

Run that command from the repository root. The change is not done, and it is not committed or pushed, until it exits 0. A narrower test filter does not replace it. Checkstyle warnings and errors stay in the log. They do not fail Maven or the GitHub Actions job. The Maven exit code decides the gate. The skill is [`.agents/skills/verify-before-github/SKILL.md`](.agents/skills/verify-before-github/SKILL.md). Development rules are in [docs/DEVELOPMENT_STANDARDS.md](docs/DEVELOPMENT_STANDARDS.md). Agent entry point: [AGENTS.md](AGENTS.md).

## What the system covers

- Quarry blocks, measurements, locations, and stock movements.
- Factory and workshop production, work orders, fuel, and consumables.
- Construction sites, installations, and project quantities.
- Sales, purchasing, invoices, customer accounts, and supplier payments.
- Incoming and outgoing checks.
- Custom customer types, stored in `customer_type_definitions`.
- Notes and descriptions in TinyMCE. Images in that HTML are media-library files.
- Excel and CSV reports.
- TOTP two-factor authentication, account lock, and database-backed settings.
- Production rollout from `/admin/deployment`, without recreating PostgreSQL or RustFS.

## Stack

| Area | Choice |
| :--- | :--- |
| Runtime | Java 25, Spring Boot 4.2.0, Spring Security 7, virtual threads |
| Data | PostgreSQL 16, Hibernate 7, Flyway, HikariCP |
| Files | RustFS (S3 API), AWS SDK for Java v2. One bucket: `erp-files` |
| UI | Thymeleaf, Tailwind CSS 4, HTMX, Alpine.js, Tabulator 6 |
| Editing | TinyMCE for notes and descriptions. FilePond for attachments |
| Tests | JUnit 5, Testcontainers 2, PMD, JaCoCo. Checkstyle reports and does not fail the build |
| Delivery | Docker image on Temurin 25. Production updates use `scripts/deploy_production.sh` or the in-app console |

## Runtime

Üretimde dört parça vardır. Docker Compose içinde `PORT` ve `SERVER_PORT` **81**’dir ve kapı `${APP_PORT:-81}:81` olarak yayınlanır. `./mvnw spring-boot:run` varsayılan profil `dev` ile **8080** dinler. PostgreSQL 16 uygulama verisini tutar. RustFS (`marble-rustfs`, servis adı `rustfs`) kova `erp-files` içinde dosyaları tutar ve API’yi kapı **9000**’de dinler. HTTPS’i sunucudaki Nginx sonlandırır. Bu depo Nginx çalıştırmaz.

Yerel stack `docker/docker-compose.yml` ile açılır. Üretim stack’i `docker-compose.prod.yml` ve `scripts/deploy_production.sh` ile açılır. systemd ile JAR kurulumu [DEPLOYMENT_LINUX.md](docs/DEPLOYMENT_LINUX.md) içindedir. O örnek `SERVER_PORT=8080` kullanır. Nginx `location /` hedefi, uygulamanın gerçekten dinlediği kapı olmalıdır.

```mermaid
flowchart LR
  browser[Tarayıcı]
  nginx[Host Nginx TLS]
  app["Spring Boot uygulama"]
  pg[PostgreSQL]
  rustfs["RustFS :9000"]

  browser -->|"HTTPS sayfa ve yükleme"| nginx
  nginx -->|"location /"| app
  app --> pg
  app -->|"S3 API, iç adres"| rustfs
  browser -->|"HTTPS /erp-files/ imzalı adres"| nginx
  nginx -->|"location ^~ /erp-files/"| rustfs
```

Ekler (`/api/upload`) imzalı bir RustFS adresiyle indirilir. TinyMCE görselleri imzalanmaz. HTML `/api/v1/media/{id}/content` saklar ve uygulama baytları kendi üzerinden akar. Ayrıntı: [docs/MEDIA.md](docs/MEDIA.md) ve [docs/storage.md](docs/storage.md).

### Ekler

Kova özeldir. Tarayıcı anahtarsız nesneyi okuyamaz.

1. Oturum açmış kullanıcı `POST /api/upload` ile dosyayı uygulamaya gönderir. Çoklu parça üst sınırı `50MB`’tır.
2. Uygulama nesneyi S3 istemcisiyle iç adrese yazar. Üretimde bu adres `RUSTFS_ENDPOINT` (varsayılan `http://rustfs:9000`) olur.
3. PostgreSQL `file_storage` satırında üst veri durur. İmzalı adres veritabanına yazılmaz.
4. Belge indirme `GET /api/upload/{id}/download-url` ile istenir. Resim süresi varsayılan **30** dakika, diğer dosyalar **5** dakikadır.
5. İmza `RUSTFS_PUBLIC_ENDPOINT` host’una yazılır. Üretim varsayılanı `https://ozerler.naklink.com`’dur.

`GET /api/upload/download/{id}` dosyayı uygulamanın içinden akar. Üretim profili açılırken `RUSTFS_PUBLIC_ENDPOINT` https olmalıdır. `RUSTFS_ACCESS_KEY` veya `RUSTFS_SECRET_KEY` boşsa açılış durur. Anahtar metni hata mesajına girmez.

`RUSTFS_SERVER_DOMAINS` ayarlanmaz. Path-style `/erp-files/<key>` için boş bırakılır.

### Medya kitaplığı

TinyMCE görselleri aynı `erp-files` kovasına gider. İkinci bir S3 istemcisi veya ikinci bir kova yoktur. Üst veri `media_asset` ve `media_association` tablolarındadır.

| Method | Path | Result |
| :--- | :--- | :--- |
| POST | `/api/v1/media/tinymce/upload` | `{ "location": "/api/v1/media/{id}/content" }` |
| GET | `/api/v1/media/{id}/content` | Görsel baytları, `ETag` ile |

Yerel profil `app.storage.type=memory` kullanır. RustFS gerekmez. Kayıt sırasında HTML içinde `data:` veya `blob:` kalırsa kayıt durur.

### Oturumlar

Oturumlar Spring Session JDBC ile PostgreSQL’dedir. Flyway `SPRING_SESSION` tablolarını kurar. `spring.session.jdbc.initialize-schema` **never**’dır. Çerez adı `SESSION`, `HttpOnly`, `SameSite=Lax`. Üretimde `SESSION_COOKIE_SECURE` varsayılanı **true**’dur. Spring Boot 4 `spring.session.store-type` değerini yok sayar. Depo, `spring-boot-starter-session-jdbc` ile seçilir.

### Şema

Flyway sürümü üretimde uygulanmış bir betik değiştirilerek düzeltilmez. Düzeltme sonraki `V*` dosyasıdır. `V44__fix_customer_type_definitions_audit_columns.sql`, `customer_type_definitions` denetim sütunlarını `varchar(128)` yapar ve tedarikçi tablolarına `AuditableEntity` sütunlarını ekler. `V42` ve `V43` olduğu gibi kalır.

## Yerel çalıştırma

Gerekli olanlar: JDK 25, Docker, ve depodaki `./mvnw`. Frontend varlıkları yeniden derlenecekse Node.js 22+.

```bash
git clone https://github.com/eminyuce/marble-erp-platform.git
cd marble-erp-platform
docker compose -f docker/docker-compose.yml up -d postgres rustfs
./mvnw -B -ntp clean verify
./mvnw spring-boot:run
```

Uygulama `http://localhost:8080` adresindedir. Giriş `http://localhost:8080/account/adminlogin/`. Compose ile kalkan uygulama `http://localhost:81` adresindedir. RustFS API `http://localhost:9000`, konsol `http://localhost:9001`.

Flyway `V4` `admin@eimece.test` hesabını oluşturur. `V34` bu hesap hâlâ ilk parola özetini taşıyorsa hesabı kapatır ve yeni parola yazmaz. Kullanmadan önce veritabanında yeni bir parola verin ve hesabı yeniden açın. O parolayı depoya yazmayın.

`.env` dosyası yoktur. Varsayılanlar `application.yml` içindedir.

| Profil | Dosya | Kullanım |
| :--- | :--- | :--- |
| `dev` (varsayılan) | `application-dev.yml` | Yerel PostgreSQL. Çerez Secure değildir |
| `local` | `application-local.yml` | H2 dosyası, Docker yok |
| `prod` | `application-prod.yml` | HTTPS. Çerez Secure |
| `test` | `src/test/resources/application-test.yml` | JUnit, H2, Flyway kapalı, depolama `memory` |

| Değişken | Anlamı | Varsayılan |
| :--- | :--- | :--- |
| `SERVER_PORT` | HTTP kapısı | `8080`. Compose `81` |
| `SPRING_PROFILES_ACTIVE` | Profil | `dev` |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | PostgreSQL | `localhost` / `5432` / `marble_erp` |
| `DB_USERNAME` / `DB_PASSWORD` | Veritabanı girişi | `marbleuser` / `marblepass` |
| `RUSTFS_ENDPOINT` | Uygulamanın S3 adresi | `http://localhost:9000`. Compose `http://rustfs:9000` |
| `RUSTFS_PUBLIC_ENDPOINT` | İmzalı adresin host’u | Geliştirmede `http://localhost:9000`. Üretim `https://ozerler.naklink.com` |
| `RUSTFS_BUCKET` | Kova | `erp-files` |
| `SESSION_COOKIE_SECURE` | Çerez yalnızca HTTPS | Geliştirmede `false`, üretimde `true` |

Üretim anahtarları süreç ortamından gelir. Kurulum betiği `/opt/marble-erp/marble-erp.env` yazar. Bu dosya depoya girmez. Betik eksik anahtarı ekler, var olan satırın üstüne yazmaz. Ayrıntılı tablo [docs/ENVIRONMENT_AND_DOCKER_VARIABLES.md](docs/ENVIRONMENT_AND_DOCKER_VARIABLES.md) içindedir.

## Üretim

PostgreSQL hacmi `docker_postgres_data` ve RustFS dizini `RUSTFS_DATA_DIR` (varsayılan `/opt/rustfs/data`) uygulama yenilemesinde silinmez.

```bash
./scripts/backup_production.sh
cd /opt/marble-erp
docker compose -f docker-compose.prod.yml pull app
docker compose -f docker-compose.prod.yml up -d --no-deps app
./scripts/rollback_production.sh
./scripts/restore_production.sh --confirm-restore /opt/marble-erp/backups/<TIMESTAMP>
```

Yeni sunucu, var olan üretimin üstüne yazmaz:

```bash
./scripts/init_fresh_install.sh /opt/marble-erp-new
```

`/admin/deployment` yalnızca `ROLE_ADMIN` görür. Sunucuda Maven çalışmaz. `/actuator/info` pom sürümünü `build-info` üzerinden okur. Gizli anahtar yoktur.

Sürüm satırı bir pull request’e veya `main`’e yapılan doğrudan gönderime yazılmaz. İnişten sonra `.github/workflows/version-bump.yml` yama sürümünü kendi commit’inde artırır. `pom.xml` içindeki `<version>` ile `application.yml` içindeki `app.version` aynıdır.

Ayrıntı: [docs/production-deploy.md](docs/production-deploy.md), [docs/DEPLOYMENT_LINUX.md](docs/DEPLOYMENT_LINUX.md), [docs/RUNNING_LOCALLY.md](docs/RUNNING_LOCALLY.md).

## Sık kullanılan adresler

| Adres | Erişim | Ne işe yarar |
| :--- | :--- | :--- |
| `/account/adminlogin/` | Herkese açık | Giriş |
| `/health/` | Herkese açık | Sağlık |
| `/actuator/health` | Herkese açık | Actuator sağlık |
| `/actuator/info` | Herkese açık | Sürüm ve çalışma bilgisi |
| `/admin/dashboard` | `ROLE_ADMIN` | Özet |
| `/blocks` | Oturum | Blok listesi |
| `/production` | Oturum | Üretim |
| `/workshop` | Oturum | Atölye |
| `/projects` | Oturum | Projeler |
| `/reports` | Oturum | Raporlar |
| `/api/upload` | Oturum | Ek yükleme |
| `/api/v1/media/tinymce/upload` | Oturum | Editör görseli |
| `/api/v1/media/{id}/content` | Oturum | Görsel içeriği |
| `/admin/deployment` | `ROLE_ADMIN` | Yayın konsolu |
| `/passport/{code}` | Herkese açık | Taş pasaportu |

## Production: Nginx dosya erişimi

HTTPS’i sunucudaki Nginx sonlandırır. Bu depo Nginx çalıştırmaz. İmzalı ek adresleri ayrı bir dosya alan adı kullanmaz:

```text
https://ozerler.naklink.com/erp-files/<key>?X-Amz-...
```

`ozerler.naklink.com` için `listen 443 ssl` sunucu bloğunun içine, `location /` satırından önce, `deploy/nginx/ozerler.naklink.com-erp-files.conf` ile aynı bloğu yapıştırın:

```nginx
location ^~ /erp-files/ {
    proxy_pass http://127.0.0.1:9000;
    proxy_http_version 1.1;
    proxy_set_header Connection "";
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
    proxy_set_header X-Forwarded-Proto $scheme;
    proxy_set_header Accept-Encoding "identity";
    proxy_request_buffering off;
    proxy_buffering off;
    client_max_body_size 0;
    proxy_connect_timeout 60s;
    proxy_read_timeout 300s;
    proxy_send_timeout 300s;
}
```

`^~` şarttır. `proxy_pass` sonunda yol yoktur. Üretim Compose API’yi `127.0.0.1:9000:9000` yayınlar. `/erp-files/` önekini, `X-Amz-...` sorgusunu ve `Host` başlığını değiştirmeyin. `RUSTFS_SERVER_DOMAINS` yazmayın.

```bash
sudo nginx -t && sudo systemctl reload nginx
```

Ortamda `RUSTFS_PUBLIC_ENDPOINT=https://ozerler.naklink.com` olmalıdır. `DB_PASSWORD`, `RUSTFS_ACCESS_KEY` ve `RUSTFS_SECRET_KEY` güçlü ve birbirinden farklı olmalıdır. `CORS_ALLOWED_ORIGIN=https://ozerler.naklink.com` olur. Nginx yenilendikten sonra uygulama yeniden başlatılır.

`location /` hedefi uygulama kapısıdır. Compose üretiminde bu kapı **81**’dir. systemd örneği **8080**’dir. Dosya bloğu her iki kurulumda da RustFS kapısı **9000**’e gider.

## License

Copyright © 2026 Özerler Mermer A.Ş. All rights reserved.
Internal enterprise resource planning platform.
