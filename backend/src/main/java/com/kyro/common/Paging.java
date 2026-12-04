package com.kyro.common;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

/**
 * Builds a safe {@link Pageable} from untrusted {@code page,size,sort} query params.
 * Size is capped at {@link #MAX_SIZE}; sort fields must be whitelisted by the caller.
 * Sort syntax: {@code field} or {@code field,desc}.
 */
public final class Paging {

    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private Paging() {}

    public static Pageable of(Integer page, Integer size, String sort, Set<String> allowedSort, Sort defaultSort) {
        int p = page == null || page < 0 ? 0 : page;
        int s = size == null || size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        Sort resolved = defaultSort;
        if (sort != null && !sort.isBlank()) {
            String[] parts = sort.split(",");
            String field = parts[0].trim();
            if (!allowedSort.contains(field)) {
                throw ApiException.badRequest("Unsupported sort field: " + field);
            }
            Sort.Direction dir = parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim()) ? Sort.Direction.DESC : Sort.Direction.ASC;
            resolved = Sort.by(dir, field);
        }
        return PageRequest.of(p, s, resolved);
    }
}
