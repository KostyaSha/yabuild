package com.github.kostyasha.yabuild.exceptions

open class ModuleNotFoundException(moduleFullPath: String?) :
    RuntimeException("Module not found for requested path : " + moduleFullPath)
