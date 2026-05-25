package com.warehouse.common;

import java.util.List;

public record PageResult<T>(List<T> records, long total, int page, int pageSize) {

    private static final int MAX_PAGE_SIZE = 200;

    public static boolean isPaged(Integer page, Integer pageSize) {
        return page != null && pageSize != null && page > 0 && pageSize > 0;
    }

    public static int normalizePage(Integer page) {
        return page == null || page < 1 ? 1 : page;
    }

    public static int normalizePageSize(Integer pageSize) {
        if (pageSize == null || pageSize < 1) {
            return 10;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    public static int offset(Integer page, Integer pageSize) {
        int normalizedPage = normalizePage(page);
        int normalizedPageSize = normalizePageSize(pageSize);
        return (normalizedPage - 1) * normalizedPageSize;
    }

    public static <T> PageResult<T> of(List<T> records, long total, Integer page, Integer pageSize) {
        return new PageResult<>(
                records == null ? List.of() : records,
                total,
                normalizePage(page),
                normalizePageSize(pageSize)
        );
    }
}
