package com.smartroute.gateway.dto;

import java.util.List;

/** Page body shared by every list endpoint (contract section 5). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages,
                              boolean first, boolean last) {
}
