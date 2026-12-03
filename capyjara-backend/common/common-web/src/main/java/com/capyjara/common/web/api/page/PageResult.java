package com.capyjara.common.web.api.page;

import java.util.List;
import java.util.Objects;

/** Shared metadata and records returned by a paginated project API. */
public record PageResult<T>(long page, int size, long total, long pages, List<T> records) {

    public PageResult {
        if (page < 1) {
            throw new IllegalArgumentException("Page number must be greater than zero");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
        if (total < 0) {
            throw new IllegalArgumentException("Total record count cannot be negative");
        }
        long expectedPages = total == 0 ? 0 : 1 + (total - 1) / size;
        if (pages != expectedPages) {
            throw new IllegalArgumentException("Page count does not match total records and page size");
        }
        records = List.copyOf(Objects.requireNonNull(records, "Page records are required"));
    }

    public static <T> PageResult<T> of(long page, int size, long total, List<T> records) {
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }
        if (total < 0) {
            throw new IllegalArgumentException("Total record count cannot be negative");
        }
        long pages = total == 0 ? 0 : 1 + (total - 1) / size;
        return new PageResult<>(page, size, total, pages, records);
    }
}
