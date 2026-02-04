package com.github.kostyasha.yabuild.exceptions;

public class ModuleNotFoundException extends RuntimeException {
    public ModuleNotFoundException(String moduleFullPath) {
        super("Module not found for requested path : " + moduleFullPath);
    }
}
