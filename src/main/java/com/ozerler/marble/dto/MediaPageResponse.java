package com.ozerler.marble.dto;

import java.util.List;

public record MediaPageResponse(List<MediaMetadataResponse> items, int page, int size, long total) {
}
