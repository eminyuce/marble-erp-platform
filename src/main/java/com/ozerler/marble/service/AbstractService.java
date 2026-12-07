package com.ozerler.marble.service;

import java.math.BigDecimal;
import java.util.Optional;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Base abstract service providing shared domain lookup guards, text normalization,
 * null-safe monetary defaults, and bounded pagination helpers for the service layer.
 */
public abstract class AbstractService {

    protected static final int BASE_DEFAULT_PAGE_SIZE = 25;
    protected static final int BASE_MAX_PAGE_SIZE = 200;

    protected <T> T requireFound(Optional<T> candidate, String notFoundMessage) {
        if (candidate == null || candidate.isEmpty()) {
            throw new IllegalArgumentException(notFoundMessage);
        }
        return candidate.get();
    }

    protected String requireNonBlank(String value, String errorMessage) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw new IllegalArgumentException(errorMessage);
        }
        return trimmed;
    }

    protected String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return trimmed;
    }

    protected String trimToEmpty(String value) {
        if (value == null) {
            return "";
        }
        return value.trim();
    }

    protected BigDecimal zeroIfNull(BigDecimal value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value;
    }

    protected Pageable boundedPage(int page, int size) {
        return PageRequest.of(normalizePageNumber(page), normalizePageSize(size));
    }

    protected Pageable boundedPage(int page, int size, Sort sort) {
        Sort effectiveSort;
        if (sort == null) {
            effectiveSort = Sort.unsorted();
        } else {
            effectiveSort = sort;
        }
        return PageRequest.of(normalizePageNumber(page), normalizePageSize(size), effectiveSort);
    }

    private static int normalizePageNumber(int page) {
        return Math.max(0, page);
    }

    private static int normalizePageSize(int size) {
        if (size <= 0) {
            return BASE_DEFAULT_PAGE_SIZE;
        }
        return Math.min(size, BASE_MAX_PAGE_SIZE);
    }
}
