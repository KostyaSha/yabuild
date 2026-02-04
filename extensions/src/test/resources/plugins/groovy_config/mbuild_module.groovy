package plugins.groovy_config

import com.github.kostyasha.yabuild.plugins.groovy_config.GroovyConfigModulePlugin
import com.github.kostyasha.yabuild.tasks.GemFetchTask

def config = plugins.init(pluginClass: GroovyConfigModulePlugin)

/**
 * Example of taks which gets credentials from GroovyConfigModulePlugin.
 */
tasks.register("gems", GemFetchTask) {
    repoUrl = "https://nexus.somedomain.com/repository/rubygems"
    gems = ["=gem1-1.45.0", "=gem2-1.43.0"]
    user = config.nexus_credentials.user
    password = config.nexus_credentials.password
}
