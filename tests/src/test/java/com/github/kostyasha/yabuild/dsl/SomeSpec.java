package com.github.kostyasha.yabuild.dsl;

import groovy.transform.CompileStatic;

@CompileStatic
public class SomeSpec extends GroovySpec {
    Tasks tasks = new Tasks(new InnerClass());
}
