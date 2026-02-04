package com.github.kostyasha.yabuild.dsl;


import com.github.kostyasha.yabuild.utils.TaskPathResolver;
import groovy.lang.Closure;
import groovy.transform.CompileStatic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

@CompileStatic
public class ProjectSpec extends GroovySpec {
    public static final Logger log = LoggerFactory.getLogger(ProjectSpec.class);

    private final List<String> includeModules = new ArrayList<>();

    private final List<ServiceEntry> serviceEntries = new ArrayList<>();

    Boolean debug;

    public Boolean getDebug() {
        return debug;
    }

    public void setDebug(boolean debug) {
        this.debug = debug;
    }

    public void includeModule(String modulePath)
    {
        log.debug("includeModule(\"{}\")", modulePath);
        // TODO relativise parent
        String child = TaskPathResolver.getChild(modulePath);
        includeModules.add(modulePath);
    }

    public List<String> getIncludeModules() {
        return includeModules;
    }

    public void services(Closure<?> closure) {
        final ServicesSpec servicesSpec = new ServicesSpec(this);

        bindClosure(servicesSpec, closure);
    }

    public void methodMissing(String name, Object arg) {
        log.debug("test");
    }

    public void addService(ServiceEntry serviceEntry) {
       serviceEntries.add(serviceEntry);
    }

    public List<ServiceEntry> getServiceEntries() {
        return serviceEntries;
    }
}
