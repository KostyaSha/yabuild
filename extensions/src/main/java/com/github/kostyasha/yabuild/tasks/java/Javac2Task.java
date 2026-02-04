package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.IncrementalProductsProvider;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.OsUtils;
import org.apache.commons.io.FileUtils;

import javax.tools.StandardJavaFileManager;
import javax.tools.*;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static com.github.kostyasha.yabuild.api.io.ProductsBuilder.newProductsBuilder;
import static java.util.Arrays.asList;

@Task
public class Javac2Task extends AbstractTask {
    @Input
    ProductsProvider sources;

    @Input(required = false)
    IncrementalProductsProvider libs;

    @Input(required = false)
    IncrementalProductsProvider classes;

//    @opts_ext =opts

    @Input(required = false)
    String target;

    @Input(required = false)
    String source;

    @Input(required = false)
    Boolean debug;

    @Output
    ProductsProvider products;

    @Override
    public void doBuild() throws YABuildException, InterruptedException {
        try {
            build();
        } catch (IOException e) {
            throw new YABuildException(e);
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
    }

    private void build() throws IOException, YABuildException, InterruptedException {
        logln("Compiling " + sources.get().size(), " classes...");

//        final File classesDir = prepareDir("classes");
        final File srcDir = prepareDir("srcs");
        final File outDir = prepareDir("out");


        final List<File> srcs = sources.get().stream().map(Product::getSrcFile).toList();
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();

        StandardJavaFileManager stdFileManager = compiler.getStandardFileManager(null,
                null,
                StandardCharsets.UTF_8
        );
        Iterable<? extends JavaFileObject> fileObjects = stdFileManager.getJavaFileObjectsFromFiles(srcs);

//        FileManagerImpl fileManager = new FileManagerImpl(stdFileManager);

        JavaCompiler.CompilationTask task = compiler.getTask(null,
                stdFileManager,
                null,
                null,
                null,
                fileObjects);

        Boolean result = task.call();
        if (result) {
            logln("Compilation has succeeded");
        } else {
            logln("Compilation FAILED");
        }


        final ArrayList<String> args = new ArrayList<>();

//        args += ['-classpath', classpath.join(File::PATH_SEPARATOR)]unless classpath.empty ?

        File argsFile = file("args-file.txt");
        FileUtils.touch(argsFile);

        try (PrintWriter pw = new PrintWriter(argsFile)) {
            pw.println("-d");
            pw.println(outDir.getAbsolutePath());

            pw.println("-sourcepath");
            pw.println(srcDir.getAbsolutePath());

            for (Product p : sources.get()) {
                pw.println(p.getSrc());
            }
        }

        OsUtils.execCmd(dir("."),
                asList("javac",
                        "@" + argsFile.getAbsolutePath()
                ));

        products = newProductsBuilder(this)
                .includeDir(relativeToParent(outDir))
                .getProductsProvider()
                .build();
    }

    private File prepareDir(String dirName) throws IOException {
        final File dir = dir(dirName);
        dir.mkdirs();

        return dir;
    }

//    private final class FileManagerImpl extends ForwardingJavaFileManager<JavaFileManager> {
//
//        public FileManagerImpl(JavaFileManager fileManager) {
//            super(fileManager);
//        }
//
//        @Override
//        public ClassLoader getClassLoader(JavaFileManager.Location location) {
//            ClassLoader def = getContextClassLoader();
//            try {
//                def.loadClass("my.dependency.MyClass");
//                System.out.println("CLASS LOADED");
//            } catch (ClassNotFoundException ex) {
//                System.out.println("NOT LOADED");
//            }
//            return def;
//        }
//    }

}
