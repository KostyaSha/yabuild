package com.github.kostyasha.yabuild.tasks.jvm

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.io.ProductsProvider
import com.github.kostyasha.yabuild.api.isolation.IsolationMode
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.dsl.ModulePluginsSpec
import com.github.kostyasha.yabuild.dsl.TaskSpec
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin

class JavaModulePlugin(name: String, module: Module) : ModulePlugin(name, module) {
    override val DSL = JavaPluginSpec(module)
}

fun ModulePluginsSpec.applyJava(configure: JavaPluginSpec.() -> Unit): JavaPluginSpec =
    (apply("java", IsolationMode.NONE) as JavaPluginSpec).apply(configure)

class JavaPluginSpec internal constructor(module: Module) {
    private val tasks = module.tasksPlugin.DSL
    val javac = tasks.register("javac", JvmCompileTask::class.java).spec<JvmCompileSpec>()
    val resources = tasks.register("resources", JvmResourcesTask::class.java).spec<JvmResourcesSpec>()
    private val archive = tasks.register("jar", JvmPackageTask::class.java)
    val jar = archive.spec<JvmPackageSpec>().apply {
        propertyMissing("classes", tasks.named("javac"))
        propertyMissing("resources", tasks.named("resources"))
    }
    val signJar = tasks.register("signJar", JvmSignJarTask::class.java).spec<JvmSigningSpec>().apply {
        propertyMissing("archive", ProductsProvider(module).apply { addFutureProduct(archive) })
    }
    val docs = tasks.register("docs", JvmDocsTask::class.java).spec<JvmDocsSpec>().apply {
        depends("javac")
    }

    private inline fun <reified S : TaskSpec> TaskInstance.spec(): S =
        (taskSpec as S).apply { group = "java" }
}
