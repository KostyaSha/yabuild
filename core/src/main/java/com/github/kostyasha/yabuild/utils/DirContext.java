package com.github.kostyasha.yabuild.utils;

public class DirContext implements AutoCloseable {
    final String oldUserDir;

    public DirContext(final String dirContext) {
        oldUserDir = System.getProperty("user.dir");
        System.setProperty("user.dir", dirContext);
    }

    @Override
    public void close() throws Exception {
        System.setProperty("user.dir", oldUserDir);
    }
}
