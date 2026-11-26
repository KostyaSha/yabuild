package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.File;
import java.io.IOException;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.github.kostyasha.yabuild.api.AbstractTask.TaskArgBuilder.taskArgs;

@Task(sharedTypes = IsolationMode.class)
public class JavaTask extends AbstractTask {

    @Input
    public String taskClass;

    /**
     * Jars or classes that will be added to classpath.
     */
    @Input(required = false)
    public ProductsProvider classpath;

    @Input
    public ProductsProvider sources;

    @Input(required = false)
    IsolationMode isolationMode = IsolationMode.ISOLATION_CLASSLOADER;

    @Output
    List<Product> out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {

        Product jar = (Product) callTask(JavaLibraryTask.class,
                taskArgs().field("sources").value(sources)
                        .field("libname").value("javatask")
                        .field("meta").value(Map.of("project", "yabuild"))
                        .field("deps").optValue(classpath));

        List<File> files = new ArrayList<>();
        files.add(jar.getSrcFile());
        if (classpath != null) {
            for (Product dependency : classpath.get()) files.add(dependency.getSrcFile());
        }

        try {
            if (isolationMode == IsolationMode.ISOLATION_FORK) {
                runForked(files);
                return;
            }
            List<URL> urls = new ArrayList<>();
            for (File file : files) urls.add(file.toURI().toURL());
            var policy = isolationMode == IsolationMode.ISOLATION_NONE
                    ? com.github.kostyasha.yabuild.api.isolation.IsolationMode.NONE
                    : com.github.kostyasha.yabuild.api.isolation.IsolationMode.CLASSLOADER;
            var module = getModule();
            ClassLoader loader = module.getProject().implementationLoader(policy, module, taskClass, null, urls);
            Thread thread = Thread.currentThread();
            ClassLoader previous = thread.getContextClassLoader();
            thread.setContextClassLoader(loader);
            try {
                JavaTaskEntryPoint.run(taskClass);
                runBuild();
            } finally {
                thread.setContextClassLoader(previous);
            }
        } catch (IOException | ReflectiveOperationException e) {
            throw new YABuildException("Cannot execute " + taskClass, e);
        }
    }

    private void runForked(List<File> files) throws IOException, InterruptedException {
        try {
            files.add(Path.of(JavaTaskEntryPoint.class.getProtectionDomain().getCodeSource().getLocation().toURI()).toFile());
        } catch (java.net.URISyntaxException e) {
            throw new YABuildException(e);
        }
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String cp = String.join(File.pathSeparator, files.stream().map(File::getAbsolutePath).toList());
        Process process = new ProcessBuilder(java, "-cp", cp, JavaTaskEntryPoint.class.getName(), taskClass)
                .inheritIO().start();
        try {
            int status = process.waitFor();
            if (status != 0) throw new YABuildException(taskClass + " exited with status " + status);
        } finally {
            if (process.isAlive()) process.destroyForcibly();
        }
    }

    /** Hook invoked after the in-process entry point has completed. */
    public void runBuild() {
    }
}
