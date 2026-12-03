package com.capyjara.common.core.enums;

/** Stable YES/NO flag codes; not applicable to the NO/null soft-delete convention. */
public enum YesNoFlagEnum {
    YES,
    NO;

    public String code() {
        return name();
    }
}
