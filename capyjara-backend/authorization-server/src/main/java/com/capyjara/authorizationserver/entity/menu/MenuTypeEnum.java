package com.capyjara.authorizationserver.entity.menu;

public enum MenuTypeEnum {
    DIRECTORY,
    PAGE;

    public String code() {
        return name();
    }
}
