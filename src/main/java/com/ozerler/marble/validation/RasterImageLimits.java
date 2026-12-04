package com.ozerler.marble.validation;

import java.nio.charset.StandardCharsets;

import com.ozerler.marble.exception.FileValidationException;

/**
 * Reads raster dimensions from the file header and rejects images that would
 * decode into an unreasonable bitmap. The client may resize a photo first;
 * this check is the one that runs on the bytes the server actually stored.
 */
final class RasterImageLimits {

    static final int MAX_EDGE_PIXELS = 8192;
    static final long MAX_PIXELS = 25_000_000L;

    private static final int PNG_DIMENSION_OFFSET = 16;
    private static final int GIF_DIMENSION_OFFSET = 6;
    private static final int BMP_DIMENSION_OFFSET = 18;
    private static final int WEBP_CHUNK_OFFSET = 12;
    private static final int BYTE_MASK = 0xFF;
    private static final long BYTE_MASK_LONG = 0xFFL;
    private static final int JPEG_SOF0 = 0xC0;
    private static final int JPEG_SOF1 = 0xC1;
    private static final int JPEG_SOF2 = 0xC2;
    private static final int JPEG_SOI = 0xD8;
    private static final int JPEG_EOI = 0xD9;
    private static final int JPEG_RST0 = 0xD0;
    private static final int JPEG_RST7 = 0xD7;
    private static final int VP8X_HEADER_LENGTH = 30;
    private static final int VP8X_WIDTH_OFFSET = 24;
    private static final int VP8X_HEIGHT_OFFSET = 27;
    private static final int FOURTEEN_BITS = 0x3FFF;
    private static final int VP8L_HEADER_LENGTH = 25;
    private static final int VP8L_SIGNATURE_OFFSET = 20;
    private static final int VP8L_SIGNATURE = 0x2F;
    private static final int VP8L_BITS_OFFSET = 21;
    private static final int VP8L_HEIGHT_SHIFT = 14;
    private static final int SHIFT_16 = 16;
    private static final int SHIFT_24 = 24;
    private static final byte[] VP8_FRAME_SYNC = {(byte) 0x9D, 0x01, 0x2A};

    private RasterImageLimits() {
    }

    static void requireWithinBounds(String extension, byte[] header) {
        Dimension size = read(extension, header);
        if (size == null) {
            return;
        }
        if (size.width() <= 0 || size.height() <= 0
                || size.width() > MAX_EDGE_PIXELS
                || size.height() > MAX_EDGE_PIXELS
                || (long) size.width() * size.height() > MAX_PIXELS) {
            throw new FileValidationException("Görsel boyutu izin verilen sınırı aşıyor");
        }
    }

    private static Dimension read(String extension, byte[] header) {
        if (header == null) {
            throw unverified();
        }
        return switch (extension) {
            case "png" -> png(header);
            case "gif" -> gif(header);
            case "bmp" -> bmp(header);
            case "jpg", "jpeg" -> jpeg(header);
            case "webp" -> webp(header);
            default -> null;
        };
    }

    private static Dimension png(byte[] header) {
        if (header.length < PNG_DIMENSION_OFFSET + 8) {
            throw unverified();
        }
        return new Dimension(u32be(header, PNG_DIMENSION_OFFSET), u32be(header, PNG_DIMENSION_OFFSET + 4));
    }

    private static Dimension gif(byte[] header) {
        if (header.length < GIF_DIMENSION_OFFSET + 4) {
            throw unverified();
        }
        return new Dimension(u16le(header, GIF_DIMENSION_OFFSET), u16le(header, GIF_DIMENSION_OFFSET + 2));
    }

    private static Dimension bmp(byte[] header) {
        if (header.length < BMP_DIMENSION_OFFSET + 8) {
            throw unverified();
        }
        int width = u32le(header, BMP_DIMENSION_OFFSET);
        int height = u32le(header, BMP_DIMENSION_OFFSET + 4);
        if (height < 0) {
            height = -height;
        }
        return new Dimension(width, height);
    }

    private static Dimension jpeg(byte[] header) {
        int index = 2;
        while (index + 8 < header.length) {
            if ((header[index] & BYTE_MASK) != BYTE_MASK) {
                index++;
                continue;
            }
            int marker = header[index + 1] & BYTE_MASK;
            if (marker == JPEG_SOF0 || marker == JPEG_SOF1 || marker == JPEG_SOF2) {
                return new Dimension(u16be(header, index + 7), u16be(header, index + 5));
            }
            if (marker == JPEG_SOI || marker == JPEG_EOI || (marker >= JPEG_RST0 && marker <= JPEG_RST7)) {
                index += 2;
                continue;
            }
            int segmentLength = u16be(header, index + 2);
            if (segmentLength < 2) {
                throw unverified();
            }
            index += 2 + segmentLength;
        }
        throw unverified();
    }

    private static Dimension webp(byte[] header) {
        if (header.length < WEBP_CHUNK_OFFSET + 4) {
            throw unverified();
        }
        String chunk = new String(header, WEBP_CHUNK_OFFSET, 4, StandardCharsets.US_ASCII);
        if ("VP8X".equals(chunk)) {
            if (header.length < VP8X_HEADER_LENGTH) {
                throw unverified();
            }
            return new Dimension(
                    1 + u24le(header, VP8X_WIDTH_OFFSET),
                    1 + u24le(header, VP8X_HEIGHT_OFFSET));
        }
        if ("VP8 ".equals(chunk)) {
            int start = indexOf(header, VP8_FRAME_SYNC);
            if (start < 0 || start + 7 > header.length) {
                throw unverified();
            }
            return new Dimension(
                    u16le(header, start + 3) & FOURTEEN_BITS,
                    u16le(header, start + 5) & FOURTEEN_BITS);
        }
        if ("VP8L".equals(chunk)) {
            boolean signatureMissing = header.length < VP8L_HEADER_LENGTH
                    || (header[VP8L_SIGNATURE_OFFSET] & BYTE_MASK) != VP8L_SIGNATURE;
            if (signatureMissing) {
                throw unverified();
            }
            int bits = u32le(header, VP8L_BITS_OFFSET);
            return new Dimension((bits & FOURTEEN_BITS) + 1, ((bits >> VP8L_HEIGHT_SHIFT) & FOURTEEN_BITS) + 1);
        }
        throw unverified();
    }

    private static int indexOf(byte[] header, byte[] needle) {
        int last = header.length - needle.length;
        for (int i = 0; i <= last; i++) {
            boolean found = true;
            for (int j = 0; j < needle.length; j++) {
                if (header[i + j] != needle[j]) {
                    found = false;
                    break;
                }
            }
            if (found) {
                return i;
            }
        }
        return -1;
    }

    private static int u16be(byte[] header, int offset) {
        return ((header[offset] & BYTE_MASK) << 8) | (header[offset + 1] & BYTE_MASK);
    }

    private static int u16le(byte[] header, int offset) {
        return (header[offset] & BYTE_MASK) | ((header[offset + 1] & BYTE_MASK) << 8);
    }

    private static int u24le(byte[] header, int offset) {
        return (header[offset] & BYTE_MASK)
                | ((header[offset + 1] & BYTE_MASK) << 8)
                | ((header[offset + 2] & BYTE_MASK) << SHIFT_16);
    }

    private static int u32be(byte[] header, int offset) {
        long value = ((header[offset] & BYTE_MASK_LONG) << SHIFT_24)
                | ((header[offset + 1] & BYTE_MASK_LONG) << SHIFT_16)
                | ((header[offset + 2] & BYTE_MASK_LONG) << 8)
                | (header[offset + 3] & BYTE_MASK_LONG);
        if (value > Integer.MAX_VALUE) {
            return Integer.MAX_VALUE;
        }
        return (int) value;
    }

    private static int u32le(byte[] header, int offset) {
        return (header[offset] & BYTE_MASK)
                | ((header[offset + 1] & BYTE_MASK) << 8)
                | ((header[offset + 2] & BYTE_MASK) << SHIFT_16)
                | ((header[offset + 3] & BYTE_MASK) << SHIFT_24);
    }

    private static FileValidationException unverified() {
        return new FileValidationException("Görsel boyutu doğrulanamadı");
    }

    private record Dimension(int width, int height) {
    }
}
