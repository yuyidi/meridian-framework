package com.meridian.modules.system.shared.model;

public enum DataScope {
    ALL(1),
    ORG_AND_CHILDREN(2),
    ORG_ONLY(3),
    SELF(4);

    private final int code;

    DataScope(int code) {
        this.code = code;
    }

    public int getCode() {
        return code;
    }

    public static DataScope fromCode(Integer code) {
        if (code == null) {
            throw new IllegalArgumentException("Data scope code is required");
        }
        return switch (code) {
            case 1 -> ALL;
            case 2 -> ORG_AND_CHILDREN;
            case 3 -> ORG_ONLY;
            case 4 -> SELF;
            default -> throw new IllegalArgumentException("Unknown data scope code: " + code);
        };
    }
}
