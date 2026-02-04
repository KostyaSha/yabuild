package com.github.kostyasha.yabuild.api.action;

public interface Action<T> {
    void apply(T type);
}
