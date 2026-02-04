package projects.tasks.scripted

tasks.registerScripted("hello1") {
    logln("Hello from ${taskName}")
}
tasks.registerScripted("hello2", ["hello1"]) {
    logln("Hello from ${taskName}")
}

tasks.registerScripted("hello3", group: "group") {
    logln("Hello from ${taskName}")
}

tasks.registerScripted("hello4", depends: ["hello3"]) {
    logln("Hello from ${taskName}")
}

tasks.registerScripted("hello5",
        depends: ["hello1"],
        description: "description",
        group: "group") {
    logln("Hello from ${taskName}")
}

tasks.registerScripted("all") {}

(1..5).each { i ->
    tasks.modify("all") {
        depends("hello" + i)
    }
}
