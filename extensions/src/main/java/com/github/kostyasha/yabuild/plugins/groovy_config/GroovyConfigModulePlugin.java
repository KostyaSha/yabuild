package com.github.kostyasha.yabuild.plugins.groovy_config;

import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.module.ModulePlugin;
import groovy.util.ConfigSlurper;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static com.github.kostyasha.yabuild.api.Project.CONFIG_DIR_HOME;
import static org.apache.commons.io.FileUtils.readFileToString;


/**
 * ATM loads '~/.yabuild/yabuild.user.groovy' as ConfigSlurper.
 * i.e.
 * <pre>
 * {@code
 *   nexus_credentials {
 *       user = "user"
 *       password = "pass"
 *   }
 * }
 * </pre>
 */
public class GroovyConfigModulePlugin extends ModulePlugin {
    public GroovyConfigModulePlugin(String name, Module module) {
        super(name, module);
    }

    Object conf = null;

    String homeDir = System.getProperty("user.home");

    public void setHomeDir(String homeDir) {
        this.homeDir = homeDir;
    }

    @Override
    public synchronized Object getDSL() {
        if (conf != null) {
            return conf;
        }

        ConfigSlurper configSlurper = new ConfigSlurper();
        try {
            File configDir = new File(homeDir, CONFIG_DIR_HOME);
            File file = new File(configDir, "yabuild.user.groovy");
            String s = readFileToString(file.getAbsoluteFile(), StandardCharsets.UTF_8);
            conf = configSlurper.parse(s);

            return conf;
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }
}
