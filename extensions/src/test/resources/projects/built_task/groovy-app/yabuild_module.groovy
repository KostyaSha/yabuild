tasks.registerFromJar("compile", "//tools:jar", "fixture.tools.GreetingTask") {
    greet("groovy")
}
tasks.registerFromJar("another", "//tools:jar", "fixture.tools.GreetingTask") {
    greet("another")
}
