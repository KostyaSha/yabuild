package com.github.kostyasha.yabuild.api

import com.github.kostyasha.yabuild.api.module.Module

open class TaskDependency(open val contextModule: Module?, open val task: String?)
