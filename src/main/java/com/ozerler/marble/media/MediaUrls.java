package com.ozerler.marble.media;

/**
 * Stable application paths stored in HTML. These never point at RustFS.
 */
public final class MediaUrls {

    public static final String CONTENT_PREFIX = "/api/v1/media/";
    private static final String CONTENT_SUFFIX = "/content";

    private MediaUrls() {
    }

    public static String content(long id) {
        return CONTENT_PREFIX + id + CONTENT_SUFFIX;
    }

    public static boolean isStoredContentPath(String value) {
        if (value == null || !value.startsWith(CONTENT_PREFIX) || value.contains("..")) {
            return false;
        }
        return idFrom(value) != null && value.equals(content(idFrom(value)));
    }

    public static Long idFrom(String src) {
        if (src == null) {
            return null;
        }
        int marker = src.indexOf(CONTENT_PREFIX);
        if (marker < 0) {
            return null;
        }
        String rest = src.substring(marker + CONTENT_PREFIX.length());
        int slash = rest.indexOf('/');
        if (slash <= 0) {
            return null;
        }
        String idText = rest.substring(0, slash);
        if (!rest.startsWith(idText + CONTENT_SUFFIX)) {
            return null;
        }
        int suffix = CONTENT_SUFFIX.length();
        if (rest.length() != idText.length() + suffix && rest.charAt(idText.length() + suffix) != '?') {
            return null;
        }
        if (!digits(idText)) {
            return null;
        }
        try {
            return Long.valueOf(idText);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static boolean digits(String value) {
        for (int index = 0; index < value.length(); index++) {
            if (!Character.isDigit(value.charAt(index))) {
                return false;
            }
        }
        return !value.isEmpty();
    }
}
