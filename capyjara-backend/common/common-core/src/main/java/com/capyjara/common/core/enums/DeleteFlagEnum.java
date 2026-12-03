package com.capyjara.common.core.enums;

/** Business-table soft-delete codes: NO for active rows, SQL NULL for deleted rows. */
public enum DeleteFlagEnum {
    NOT_DELETED("NO"),
    DELETED(null);

    private final String code;

    DeleteFlagEnum(String code) {
        this.code = code;
    }

    /** Returns null for DELETED; persist it as SQL NULL, not the text "NULL". */
    public String code() {
        return code;
    }
}
