package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.exceptions.YABuildException;

public interface InputProvider<T> {
    /**
     * If object is mutable, then we need to get real object.
     * I.e. TaskInstance may return any value.
     */
    default Object getProvider() {
        return this;
    }

    /**
     * Called during task field initialization.
     * I.e. ProductsProvider needs replace TaskInstance with Products.
     */
    default void onTaskInitialize() throws YABuildException {
    }

    T get() throws YABuildException;

}
