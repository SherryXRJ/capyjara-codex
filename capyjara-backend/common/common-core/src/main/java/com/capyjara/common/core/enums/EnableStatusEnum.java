package com.capyjara.common.core.enums;

/** Stable STATUS dictionary codes shared by user, role and menu status fields. */
public enum EnableStatusEnum {
    ENABLED,
    DISABLED;

    public String code() {
        return name();
    }
}
