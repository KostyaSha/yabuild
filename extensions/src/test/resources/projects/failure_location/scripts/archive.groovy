["brokenGroovy"].each { name ->
    tasks.registerScripted(name) {
        throw new IllegalStateException("archive missing")
    }
}
