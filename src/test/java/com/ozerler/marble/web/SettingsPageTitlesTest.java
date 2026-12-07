package com.ozerler.marble.web;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;

class SettingsPageTitlesTest {

    private static final Path TEMPLATES = Path.of("src/main/resources/templates/admin/settings");

    @Test
    void everySettingsSectionAndChildPageHasATitle() throws Exception {
        String settings = Files.readString(TEMPLATES.resolve("index.html"), StandardCharsets.UTF_8);
        Assertions.assertThat(settings)
                .contains("pageTitle()")
                .contains("Genel Ayarlar")
                .contains("İki Faktörlü Doğrulama")
                .contains("İstek Sınırlandırma")
                .contains("SMTP Posta Sunucusu")
                .contains("E-Posta Şablonları")
                .contains("Araçlar ve Bakım")
                .contains("Yedekleme ve RustFS")
                .contains("class=\"admin-page-title\"");

        String logs = Files.readString(TEMPLATES.resolve("logs.html"), StandardCharsets.UTF_8);
        Assertions.assertThat(logs)
                .contains("class=\"admin-page-title\"")
                .contains("Uygulama Logları")
                .contains("class=\"text-xs text-slate-500 font-medium\"")
                .contains("Kayıtlı sistem olaylarını ve hata kayıtlarını inceleyin.")
                .contains("fragments/list-chrome :: breadcrumb('Uygulama Logları & Analiz')");
        Assertions.assertThat(logs.indexOf("list-chrome :: breadcrumb"))
                .isLessThan(logs.indexOf("admin-page-title"));
        Assertions.assertThat(logs.indexOf("admin-page-title"))
                .isLessThan(logs.indexOf("admin/settings/sidebar"));

        String deployment = Files.readString(
                Path.of("src/main/resources/templates/admin/deployment.html"), StandardCharsets.UTF_8);
        Assertions.assertThat(deployment)
                .contains("class=\"admin-page-title\"")
                .contains("Yeni Gelişmeleri Sahaya Taşı")
                .contains("class=\"text-xs text-slate-500 font-medium\"")
                .contains("Son sürümü sunucuya indirir ve uygulamayı yeniden başlatır.");
        Assertions.assertThat(deployment.indexOf("admin-page-title"))
                .isLessThan(deployment.indexOf("admin/settings/sidebar"));
        Assertions.assertThat(Files.readString(TEMPLATES.resolve("template-form.html"), StandardCharsets.UTF_8))
                .contains("class=\"admin-page-title\"")
                .contains("E-posta şablonunu düzenle");
        Assertions.assertThat(Files.readString(TEMPLATES.resolve("template-preview.html"), StandardCharsets.UTF_8))
                .contains("class=\"admin-page-title\"")
                .contains("E-posta şablonu canlı önizleme");
    }
}
