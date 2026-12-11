package com.ozerler.marble.web;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NotesHtmlTest {

    private final NotesHtml notesHtml = new NotesHtml();

    @Test
    @DisplayName("Plain notes stay escaped and editor marks are kept")
    void plainTextEscapesAndEditorMarksStay() {
        Assertions.assertThat(notesHtml.render(null)).isEmpty();
        Assertions.assertThat(notesHtml.render("  ")).isEmpty();
        Assertions.assertThat(notesHtml.render("3 < 5")).isEqualTo("3 &lt; 5");
        Assertions.assertThat(notesHtml.render("<p><strong>Kalın</strong> not</p>"))
                .isEqualTo("<p><strong>Kalın</strong> not</p>");
    }

    @Test
    @DisplayName("Script and javascript links are removed")
    void dangerousMarkupIsRemoved() {
        Assertions.assertThat(notesHtml.render("<script>alert(1)</script><p>Not</p>"))
                .isEqualTo("&lt;script&gt;alert(1)&lt;/script&gt;<p>Not</p>");
        Assertions.assertThat(notesHtml.render("<a href=\"javascript:alert(1)\">bağ</a>"))
                .doesNotContain("javascript:");
        Assertions.assertThat(notesHtml.render("<a href=\"https://ozerler.example/not\">bağ</a>"))
                .contains("href=\"https://ozerler.example/not\"");
        Assertions.assertThat(notesHtml.render("<p style=\"text-align: center\">Orta</p>"))
                .contains("style=\"text-align: center\"");
        String taskList = "<ul data-type=\"taskList\"><li data-type=\"taskItem\" data-checked=\"false\">İş</li></ul>";
        Assertions.assertThat(notesHtml.render(taskList))
                .contains("data-type=\"taskList\"")
                .contains("data-checked=\"false\"");
        Assertions.assertThat(notesHtml.render("<h1>Başlık</h1>")).isEqualTo("<h1>Başlık</h1>");
        Assertions.assertThat(notesHtml.render("<img src=\"/api/v1/media/4/content\" alt=\"Blok\">"))
                .contains("src=\"/api/v1/media/4/content\"");
        Assertions.assertThat(notesHtml.render("<table><tr><td colspan=\"2\">Hücre</td></tr></table>"))
                .contains("colspan=\"2\"");
    }
}
