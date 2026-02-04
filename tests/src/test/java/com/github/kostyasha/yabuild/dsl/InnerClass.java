package com.github.kostyasha.yabuild.dsl;

import groovy.transform.CompileStatic;

@CompileStatic
public class InnerClass {
    private String privateMethod() {
        return "private";
    }

    public String publicMethod() {
        return "public";
    }
}
