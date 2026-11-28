package com.github.kostyasha.yabuild.commands

import com.github.kostyasha.yabuild.api.Extension

/** Compatibility interface for existing command plugins. */
@Extension
@Deprecated("Use CmdPlugin", ReplaceWith("CmdPlugin"))
interface YABuildCmd : CmdPlugin
