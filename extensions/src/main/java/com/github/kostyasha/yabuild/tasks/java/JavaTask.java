package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.lang.reflect.InvocationTargetException;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.github.kostyasha.yabuild.api.AbstractTask.TaskArgBuilder.taskArgs;

@Task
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

        final ProductsProvider classes = (ProductsProvider) callTask(JavacTask.class,
                Map.of("sources", sources,
                        "libs", classpath));

        logln("Listing compiled classes:");
        classes.get().forEach(p -> logln(p.toString()));

        Product jarProvider = (Product) callTask(JavaLibraryTask.class,
                taskArgs().field("sources").value(sources)
                        .field("libname").value("javatask")
                        .field("meta").value(Map.of("project", "yabuild"))
                        .field("deps").value(classpath)
                );

        List<URL> urls = new ArrayList<>();

        for (Product pr : classpath.get()) {
            try {
                urls.add(pr.getSrcFile().toURI().toURL());
            } catch (MalformedURLException e) {
                throw new RuntimeException(e);
            }
        }
        try {
            urls.add(jarProvider.getSrcFile().toURI().toURL());
        } catch (MalformedURLException e) {
            throw new RuntimeException(e);
        }
        URL[] urlss = new URL[urls.size()];
        final ClassLoader parent = getClass().getClassLoader();
        final ClassLoader classLoader = new URLClassLoader(urls.toArray(urlss), parent);

        try {
            final Class<?> custom = Class.forName(taskClass, true, classLoader);
            custom.getConstructor().newInstance();

        } catch (ClassNotFoundException | NoSuchMethodException | InvocationTargetException | InstantiationException |
                 IllegalAccessException e) {
            throw new RuntimeException(e);
        }

        final Thread isolatedThread = new Thread(this::runBuild, "isolated");
        isolatedThread.setContextClassLoader(classLoader);
        try {
            isolatedThread.start();
            isolatedThread.join();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    public void runBuild() {
        logln("hellow");
    }
}
