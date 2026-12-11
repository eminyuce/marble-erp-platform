package com.ozerler.marble.web;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.ozerler.marble.media.MediaUrls;

/**
 * Renders note HTML produced by the TinyMCE editor. Plain text stays escaped.
 * Only the marks the editor emits are kept.
 */
@Component("notesHtml")
public class NotesHtml {

    private static final Set<String> ALLOWED = Set.of(
            "p", "br", "strong", "b", "em", "i", "u", "s", "sub", "sup", "ul", "ol", "li",
            "h1", "h2", "h3", "h4", "h5", "h6", "blockquote", "pre", "code", "a", "span", "hr", "img",
            "table", "thead", "tbody", "tr", "th", "td");
    private static final Pattern TAG = Pattern.compile("(?is)<\\s*(/?)\\s*([a-z0-9]+)\\b([^>]*)>");
    private static final Pattern ATTR = Pattern.compile(
            "(?is)\\b(href|src|style|class|colspan|rowspan|data-type|data-checked|data-id|data-label)"
                    + "\\s*=\\s*(\"[^\"]*\"|'[^']*')");

    public String render(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        if (raw.indexOf('<') < 0) {
            return escape(raw).replace("\n", "<br>");
        }
        return keepAllowed(raw);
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
            } else {
                out.append(escape(matcher.group()));
            }
            cursor = matcher.end();
        }
        out.append(escape(html.substring(cursor)));
        return out.toString();
    }

    private static String safeTag(String closing, String name, String attributes) {
        if ("br".equals(name) || "hr".equals(name)) {
            return "<" + name + ">";
        }
        if (closing != null && !closing.isEmpty()) {
            return "</" + name + ">";
        }
        String kept = safeAttributes(name, attributes);
        if (kept.isEmpty()) {
            return "<" + name + ">";
        }
        return "<" + name + " " + kept + ">";
    }

    private static String safeAttributes(String name, String attributes) {
        if (attributes == null || attributes.isBlank()) {
            return "";
        }
        StringBuilder kept = new StringBuilder();
        Matcher matcher = ATTR.matcher(attributes);
        while (matcher.find()) {
            String key = matcher.group(1).toLowerCase(Locale.ROOT);
            String quoted = matcher.group(2);
            String value = quoted.substring(1, quoted.length() - 1).trim();
            String safe = safeAttribute(name, key, value);
            if (!safe.isEmpty()) {
                if (!kept.isEmpty()) {
                    kept.append(' ');
                }
                kept.append(key).append("=\"").append(safe).append('"');
            }
        }
        if ("a".equals(name) && kept.indexOf("href=") >= 0) {
            kept.append(" rel=\"noopener noreferrer\"");
        }
        return kept.toString();
    }

    private static String safeAttribute(String name, String key, String value) {
        if ("href".equals(key) && "a".equals(name)) {
            return safeUrl(value, false);
        }
        if ("src".equals(key) && "img".equals(name)) {
            return safeUrl(value, true);
        }
        if ("style".equals(key)) {
            return safeAlign(value);
        }
        if ("class".equals(key) && "span".equals(name)
                && ("erp-mention".equals(value) || "erp-hashtag".equals(value))) {
            return value;
        }
        if (("colspan".equals(key) || "rowspan".equals(key)) && ("td".equals(name) || "th".equals(name))
                && value.matches("[1-9]\\d{0,2}")) {
            return value;
        }
        if ("data-type".equals(key)) {
            return safeDataType(name, value);
        }
        if ("data-checked".equals(key) && "li".equals(name)) {
            if ("true".equals(value) || "false".equals(value)) {
                return value;
            }
            return "";
        }
        if (("data-id".equals(key) || "data-label".equals(key)) && "span".equals(name)) {
            return escape(value);
        }
        return "";
    }

    private static String safeDataType(String name, String value) {
        if ("ul".equals(name) && "taskList".equals(value)) {
            return value;
        }
        if ("li".equals(name) && "taskItem".equals(value)) {
            return value;
        }
        if ("span".equals(name) && ("mention".equals(value) || "hashtag".equals(value))) {
            return value;
        }
        return "";
    }

    private static String safeAlign(String value) {
        StringBuilder kept = new StringBuilder();
        String[] parts = value.split(";");
        for (String part : parts) {
            String piece = safeDeclaration(part.trim());
            if (piece.isEmpty()) {
                continue;
            }
            if (!kept.isEmpty()) {
                kept.append("; ");
            }
            kept.append(piece);
        }
        return kept.toString();
    }

    private static String safeDeclaration(String declaration) {
        int colon = declaration.indexOf(':');
        if (colon < 1) {
            return "";
        }
        String key = declaration.substring(0, colon).trim().toLowerCase(Locale.ROOT);
        String raw = declaration.substring(colon + 1).trim();
        if ("text-align".equals(key)) {
            String align = raw.toLowerCase(Locale.ROOT);
            if ("left".equals(align) || "center".equals(align) || "right".equals(align) || "justify".equals(align)) {
                return "text-align: " + align;
            }
            return "";
        }
        if ("color".equals(key) || "background-color".equals(key)) {
            if (raw.matches("#[0-9a-fA-F]{3}|#[0-9a-fA-F]{6}")) {
                return key + ": " + raw;
            }
            return "";
        }
        if ("font-size".equals(key) && raw.matches("\\d{1,2}pt")) {
            return "font-size: " + raw;
        }
        if ("font-family".equals(key) && raw.matches("[A-Za-z0-9 ,'\"]+") && raw.indexOf('(') < 0) {
            return "font-family: " + escape(raw);
        }
        return "";
    }

    private static String safeUrl(String value, boolean image) {
        String lower = value.toLowerCase(Locale.ROOT);
        if (lower.startsWith("https://") || lower.startsWith("http://") || lower.startsWith("mailto:")) {
            return escape(value);
        }
        if (image && lower.startsWith("data:image/")) {
            return escape(value);
        }
        if (image && MediaUrls.isStoredContentPath(value)) {
            return value;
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
