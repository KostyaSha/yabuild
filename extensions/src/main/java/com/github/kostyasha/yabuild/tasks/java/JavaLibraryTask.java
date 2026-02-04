package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.api.io.StringsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.github.kostyasha.yabuild.api.AbstractTask.TaskArgBuilder.taskArgs;
import static com.github.kostyasha.yabuild.utils.ProductUtils.expand;
import static java.util.Arrays.asList;


@Task
public class JavaLibraryTask extends AbstractTask {

    /**
     * The number of files for compilation. If argument contains reference to task, it will be executed.
     */
    @Input
    ProductsProvider sources;

    /**
     * Resource files that will be added to jar.
     */
    @Input(required = false)
    IncrementalProductsProvider resources;

    /**
     * Jars which should be in build and runtime classpath.
     */
    @Input(required = false)
    ProductsProvider resourceJars;

    /**
     * Compile dependencies.
     * For example, annotations processors.
     * TODO renamed
     */
    @Input(required = false)
    ProductsProvider annotationProcessors;

    /**
     * List of compile dependencies.
     */
    @Input(required = false)
    IncrementalProductsProvider deps;

//    @Input(required = false)
//    String filterDeps;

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

    /**
     * jar file name.
     */
    @Input(required = false)
    String libname = "lib";

    /**
     * Additional meta for out product.
     */
    @Input(required = false)
    Map<String, String> meta = new HashMap<>();

    @Input(required = false)
    String javaTarget;

    @Input(required = false)
    String javaSource;

    @Output
    Product out;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        Set<Product> build = transitiveTagDeps(asList(deps, resourceJars, annotationProcessors),
                "deps", null);
        Set<Product> compile = transitiveDeps(deps, resourceJars);
        Set<Product> runtime = transitiveTagDeps(asList(deps, runtimeDeps), "runtime_deps", null);

        final ProductsProvider classes = (ProductsProvider)
                callTask(JavacTask.class,
                        field("sources").value(sources)
                                .field("libs").value(build)
                                .field("javacOpts").optValue(javacOpts)
                                .field("javaTarget").optValue(javaTarget)
                                .field("javaSource").optValue(javaSource));

        final List<Product> forJar = expand(classes,
                resources
//                pdigest,
//                manifest(libs)
        );

        Product jar = (Product) callTask(JarTask.class, taskArgs()
                .field("name").value(libname)
                .field("classes").value(forJar)
                .field("sources").value(sources)
        );
        final Map<Object, Object> finalMeta = new HashMap<>();
        finalMeta.put("deps", compile);
        finalMeta.put("runtimeDeps", runtime);
        finalMeta.putAll(meta);

        out = Product.withMeta(jar, finalMeta);
        if (meta != null) {
            out.getMeta().putAll(meta);
        }
    }

    public static Set<Product> transitiveDeps(Object... objects) throws YABuildException {
        return transitiveInternal(Arrays.stream(objects)
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()),
                new HashSet<>(), "deps", null);
    }

    /**
     * @param deps   objects that contains only Products.
     * @param tag    key name in product's meta.
     * @param filter TODO
     */
    public static Set<Product> transitiveTagDeps(Set<Object> deps, String tag, Object filter)
            throws YABuildException {
        return transitiveInternal(deps, new HashSet<>(), tag, filter);
    }

    public static Set<Product> transitiveTagDeps(List<Object> deps, String tag, Object filter)
            throws YABuildException {
        return transitiveInternal(deps.stream()
                        .filter(Objects::nonNull)
                        .collect(Collectors.toSet()),
                new HashSet<>(), tag, filter);
    }

    public static Set<Product> transitiveInternal(Set<Object> deps,
                                                  Set<Product> transitive,
                                                  String tag,
                                                  Object filter)
            throws YABuildException {
        //expanded = t.expand([deps] => (filter || '**/*'))
        final List<Product> expanded = expandProducts(deps);
        for (Product dep : expanded) {
            // For products that come from meta we should replace relative path to absolute,
            // either after usage in other module their file path will be unknown.
            // TODO refactor and solve in context of contextual Products.
            dep = Product.newProduct(dep.getSrcFile().getAbsolutePath(), dep.getDst(), dep.getMeta());
            transitive.add(dep);

            if (dep.getMeta().containsKey(tag)) {
                final Set<Object> d = (Set<Object>) dep.getMeta().get(tag);

                transitiveInternal(d, transitive, tag, null);
            }
        }
        return transitive;
    }
}
