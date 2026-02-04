package com.github.kostyasha.yabuild.api;

public enum ChangeStatus {

    ALWAYSRUN(0, "ALWAYSRUN"),
    NEW(1, "NEW"), // didn't exist on previous run
    CHANGED(2, "CHANGED"), // changes found
    UPTODATE(3, "UP-TO DATE"), // no changes
    NOINPUT(4, "NO-INPUT"),
    IGNORE(5, "IGNORE"); // i.e. secret no influence

    public final int level;
    public final String text;

    ChangeStatus(int level, String text) {
        this.level = level;
        this.text = text;
    }
}
