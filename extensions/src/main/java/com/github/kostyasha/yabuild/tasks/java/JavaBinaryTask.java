package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.api.io.StringsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.tasks.TextTask;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static com.github.kostyasha.yabuild.api.AbstractTask.TaskArgBuilder.taskArgs;
import static com.github.kostyasha.yabuild.tasks.java.JavaLibraryTask.transitiveDeps;
import static com.github.kostyasha.yabuild.tasks.java.JavaLibraryTask.transitiveTagDeps;
import static com.github.kostyasha.yabuild.utils.ProductUtils.copySmart;
import static com.github.kostyasha.yabuild.utils.ProductUtils.expand;

@Task
public class JavaBinaryTask extends AbstractTask {
    /**
     * Files for compilation.
     */
    @Input
    ProductsProvider sources;

    /**
     * List of resource files that will be added to final jar.
     */
    @Input(required = false)
    ProductsProvider resources;

    /**
     * List of jar files, that should be in classpath during compilation and runtime.
     */
    @Input(required = false)
    ProductsProvider resourceJars;

    /**
     * List of deps used exclusively during compilation.
     * For example: annotations processors.
     * TODO rename.
     */
    @Input(required = false)
    ProductsProvider annotationProcessors;

    /**
     * List of compile dependencies.
     */
    @Input(required = false)
    ProductsProvider deps;

    /**
     * List of runtime dependencies.
     */
    @Input(required = false)
    ProductsProvider runtimeDeps;

    /**
     * javac options.
     */
    @Input(required = false)
    StringsProvider javacOpts;

    @Input(required = false)
    String libname;

    @Input(required = false)
    Map<String, String> meta = new HashMap<>();

    @Input(required = false)
    String mainClass;

    @Input(required = false)
    String javaTarget;

    @Input(required = false)
    String javaSource;

    @Output
    ProductsProvider out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        final Set<Product> build = transitiveDeps(deps, resourceJars, annotationProcessors);
        final Set<Product> compile = transitiveDeps(deps, resourceJars);
        final Set<Product> runtime = transitiveTagDeps(Set.of(deps, resourceJars), "runtime_deps", null);
        List<Product> libs = expandProducts(compile, runtime);

        ProductsProvider classes = null;
        if (!sources.isEmpty()) {
            classes = (ProductsProvider) callTask(JavacTask.class,
                    taskArgs().field("sources").value(sources)
                            .field("libs").value(build)
                            .field("opts").optValue(javacOpts)
                            .field("target").optValue(javaTarget)
                            .field("source").optValue(javaSource)
            );
        }

        final String digest = expand(classes, resources, libs).stream()
                .map(pr -> pr.getDst() + " " + pr.getDigestHex())
                .collect(Collectors.joining("\n"));

        Product pdigest = (Product) callTask(TextTask.class, taskArgs()
                .field("text").value(digest)
                .field("fileName").value("digest.txt"));

        final List<Product> forJar = expand(classes,
                resources,
                pdigest,
                manifest(libs));

        Product jar = (Product) callTask(JarTask.class, taskArgs()
                .field("classes").value(forJar)
                .field("sources").value(sources)
                .field("name").value(libname)
        );

        final Map<Object, Object> finalMeta = new HashMap<>();
        finalMeta.put("deps", compile);
        finalMeta.put("runtime_deps", runtimeDeps);
        finalMeta.putAll(meta);
        Product.withMeta(jar, finalMeta);


        final List<Product> outProducts = copySmart(
                expandProducts(jar, libs),
                dir("out"),
                this,
                false);

        out = new ProductsProvider(this, outProducts);
    }

    public Product manifest(List<Product> libs) throws YABuildException {
        final HashMap<String, String> entries = new HashMap<>();
        entries.put("Class-Path", libs.stream()
                .map(Product::getDst)
                .collect(Collectors.joining(" ")));

        return (Product) callTask(JarManifestTask.class,
                field("values").value(entries));
    }
}
