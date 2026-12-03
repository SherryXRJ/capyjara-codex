package com.capyjara.common.core.enums;

/** Stable USER_TYPE dictionary codes; display labels are maintained in the database. */
public enum UserTypeEnum {
    WEB("web"),
    CLIENT("client");

    private final String subjectPrefix;

    UserTypeEnum(String subjectPrefix) {
        this.subjectPrefix = subjectPrefix;
    }

    public String code() {
        return name();
    }

    public String subjectPrefix() {
        return subjectPrefix;
    }
}
