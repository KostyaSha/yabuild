package projects.expand

tasks.registerScripted("expand") {
    outt = expandProducts("src")
    logln(outt.size)
}

