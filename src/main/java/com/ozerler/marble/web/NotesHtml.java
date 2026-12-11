package com.ozerler.marble.web;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Renders note HTML produced by the TipTap editor. Plain text stays escaped.
 * Only the marks the editor emits are kept.
 */
@Component("notesHtml")
public class NotesHtml {

    private static final Set<String> ALLOWED = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s", "ul", "ol", "li",
            "h1", "h2", "h3", "blockquote", "a", "span");
    private static final Pattern DANGEROUS_BLOCK = Pattern.compile(
            "(?is)<(script|style|iframe|object|embed)\\b[^>]*>.*?</\\1>");
    private static final Pattern TAG = Pattern.compile("(?is)<\\s*(/?)\\s*([a-z0-9]+)\\b([^>]*)>");
    private static final Pattern HREF = Pattern.compile("(?is)\\bhref\\s*=\\s*(\"[^\"]*\"|'[^']*')");

    public String render(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String withoutDanger = DANGEROUS_BLOCK.matcher(raw).replaceAll("");
        if (withoutDanger.indexOf('<') < 0) {
            return escape(withoutDanger).replace("\n", "<br>");
        }
        return keepAllowed(withoutDanger);
    }

    private static String keepAllowed(String html) {
        Matcher matcher = TAG.matcher(html);
        StringBuilder out = new StringBuilder();
        int cursor = 0;
        while (matcher.find()) {
            out.append(escape(html.substring(cursor, matcher.start())));
            String closing = matcher.group(1);
            String name = matcher.group(2).toLowerCase(Locale.ROOT);
            if (ALLOWED.contains(name)) {
                out.append(safeTag(closing, name, matcher.group(3)));
            }
            cursor = matcher.end();
        }
        out.append(escape(html.substring(cursor)));
        return out.toString();
    }

    private static String safeTag(String closing, String name, String attributes) {
        if ("br".equals(name)) {
            return "<br>";
        }
        if (closing != null && !closing.isEmpty()) {
            return "</" + name + ">";
        }
        if ("a".equals(name)) {
            String href = safeHref(attributes);
            if (href.isEmpty()) {
                return "<a>";
            }
            return "<a href=\"" + href + "\" rel=\"noopener noreferrer\">";
        }
        return "<" + name + ">";
    }

    private static String safeHref(String attributes) {
        if (attributes == null) {
            return "";
        }
        Matcher matcher = HREF.matcher(attributes);
        if (!matcher.find()) {
            return "";
        }
        String quoted = matcher.group(1);
        String value = quoted.substring(1, quoted.length() - 1).trim();
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:")) {
            return escape(value);
        }
        return "";
    }

    private static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
