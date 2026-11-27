package com.github.kostyasha.yabuild.tasks.maven

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.dsl.kts.TasksDsl
import com.github.kostyasha.yabuild.tasks.input

fun TasksDsl.mavenRepo(name: String, configure: MavenRepoSpec.() -> Unit): TaskInstance =
    register(name, MavenRepoTask::class, MavenRepoSpec::class, configure)

class MavenRepoSpec(task: TaskInstance) : TaskSpec(task) {
    // Groovy assignments continue through TaskSpec, including task references resolved at build time.
    @get:JvmName("artifacts") @set:JvmName("artifacts")
    var artifacts by input(MavenRepoTask::artifacts, emptyList())

    @get:JvmName("resolution") @set:JvmName("resolution")
    var resolution by input(MavenRepoTask::resolution, MavenResolution.DIRECT)

    @get:JvmName("lockFile") @set:JvmName("lockFile")
    var lockFile by input(MavenRepoTask::lockFile, null)

    @get:JvmName("mavenRepo") @set:JvmName("mavenRepo")
    var mavenRepo by input(MavenRepoTask::mavenRepo, MavenRepo.MAVEN_CENTRAL)

    @get:JvmName("cacheDirectory") @set:JvmName("cacheDirectory")
    var cacheDirectory by input(MavenRepoTask::cacheDirectory, null)
}
