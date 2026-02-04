package com.github.kostyasha.yabuild.dsl;

import com.github.kostyasha.yabuild.plugins.project.ProjectPlugin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ServicesSpec extends GroovySpec {

    public static final Logger log = LoggerFactory.getLogger(ServicesSpec.class);

    private final ProjectSpec projectSpec;

    public ServicesSpec(ProjectSpec projectSpec) {
        this.projectSpec = projectSpec;
    }

//    public void methodMissing(String name, Object arg) {
//        log.debug("test");
//    }

    public ServiceEntry apply(Class<ProjectPlugin> clazz) {
        final ServiceEntry serviceEntry = new ServiceEntry();
        projectSpec.addService(serviceEntry);
        serviceEntry.setClass(clazz);
        return serviceEntry;
    }

}
