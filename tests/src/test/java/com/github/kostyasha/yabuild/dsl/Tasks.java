package com.github.kostyasha.yabuild.dsl;

import groovy.transform.CompileStatic;

@CompileStatic
@DSLControlled
public class Tasks {
    private final InnerClass innerClass;

    public Tasks(InnerClass innerClass) {
        this.innerClass = innerClass;
    }

    @CompileStatic
    private String privateMethod() {
//        return innerClass.privateMethod();
        return "";
    }

    @CompileStatic
    @DSLAllow
    public String publicMethod() {
        return innerClass.publicMethod();
    }
}
