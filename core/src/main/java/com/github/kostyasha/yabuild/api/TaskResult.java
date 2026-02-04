package com.github.kostyasha.yabuild.api;

public enum TaskResult {
//    SKIP("SKIP", 4),
    UPTODATE("UPTODATE", 3),
    SUCCESS("SUCCESS", 2),
    FAIL("FAIL", 1);

    private final String message;
    private final int ordinal;

    TaskResult(String message, int ordinal) {
        this.message = message;
        this.ordinal = ordinal;
    }

    public String getMessage() {
        return message;
    }

    public int getOrdinal() {
        return ordinal;
    }
}
