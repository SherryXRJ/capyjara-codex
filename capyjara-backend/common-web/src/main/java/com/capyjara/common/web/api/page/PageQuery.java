package com.capyjara.common.web.api.page;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/** Shared query parameters for paginated project APIs. */
public class PageQuery {

    @Min(1)
    private long page = 1;

    @Min(1)
    @Max(100)
    private int size = 20;

    public long getPage() {
        return page;
    }

    public void setPage(long page) {
        this.page = page;
    }

    public int getSize() {
        return size;
    }

    public void setSize(int size) {
        this.size = size;
    }
}
