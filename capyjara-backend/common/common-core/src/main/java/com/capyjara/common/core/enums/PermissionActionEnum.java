package com.capyjara.common.core.enums;

/** Stable built-in permission action codes shared by management APIs and authorization data. */
public enum PermissionActionEnum {
    QUERY("query", "查询", "查询数据", 1),
    CREATE("create", "新增", "新增数据", 2),
    DELETE("delete", "删除", "删除数据", 3),
    UPDATE("update", "修改", "修改数据", 4),
    IMPORT("import", "导入", "导入数据", 5),
    EXPORT("export", "导出", "导出数据", 6);

    private final String code;
    private final String displayName;
    private final String description;
    private final int sortOrder;

    PermissionActionEnum(String code, String displayName, String description, int sortOrder) {
        this.code = code;
        this.displayName = displayName;
        this.description = description;
        this.sortOrder = sortOrder;
    }

    public String code() {
        return code;
    }

    public String displayName() {
        return displayName;
    }

    public String description() {
        return description;
    }

    public int sortOrder() {
        return sortOrder;
    }
}
