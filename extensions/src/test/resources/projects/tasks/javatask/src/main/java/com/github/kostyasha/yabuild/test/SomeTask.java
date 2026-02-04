package com.github.kostyasha.yabuild.test;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import okhttp3.OkHttpClient;

public class SomeTask extends AbstractTask {
    public void doBuild() throws YABuildException {
        logln("hello world");
    }
}
