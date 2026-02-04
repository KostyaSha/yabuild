package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.module.Module;

public class DirectoryBuilder {
    private transient final Module contextModule;
    private final String dir;

    public DirectoryBuilder(Module contextModule, String dir) {
        this.contextModule = contextModule;
        this.dir = dir;
    }
    public DirectoryProvider get() {
        return new DirectoryProvider(contextModule, dir);
    }
}
