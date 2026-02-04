package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.OsUtils;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.util.ArrayList;

import static com.github.kostyasha.yabuild.api.io.ProductsBuilder.newProductsBuilder;
import static com.github.kostyasha.yabuild.utils.JavaUtils.createClassPath;
import static java.util.Arrays.asList;

@Task
public class JavacTask extends AbstractTask {
    @Input
    ProductsProvider sources;

    @Input(required = false)
    ProductsProvider libs;

    @Input(required = false)
    ProductsProvider classes;

//    @opts_ext =opts

    @Input(required = false)
    String targetLevel;

    @Input(required = false)
    String sourceLevel;

    @Input(required = false)
    Boolean debug;

    @Output
    ProductsProvider products;

    @Input(required = false)
    String javaHome = System.getProperty("java.home");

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

        final ArrayList<String> args = new ArrayList<>();

//        args += ['-classpath', classpath.join(File::PATH_SEPARATOR)]unless classpath.empty ?

        File argsFile = file("args-file.txt");
        FileUtils.touch(argsFile);

        try (PrintWriter pw = new PrintWriter(argsFile)) {
            pw.println("-encoding");
            pw.println("UTF-8");

            pw.println("-d");
            pw.println(outDir.getAbsolutePath());

            if (targetLevel != null) {
                pw.println("-target");
                pw.println(targetLevel);
            }
            if (sourceLevel != null) {
                pw.println("-sources");
                pw.println(sourceLevel);
            }

            if (libs != null && !libs.get().isEmpty()) {
                pw.println("-classpath");
                pw.println(createClassPath(libs.get()));
            }

            pw.println("-sourcepath");
            pw.println(srcDir.getAbsolutePath());

            for (Product p : sources.get()) {
                pw.println(p.getSrc());
            }
        }

        OsUtils.execCmd(dir("."),
                asList(javaHome + "/bin/javac",
                        "@" + argsFile.getAbsolutePath()
                ));

        products = newProductsBuilder(this)
                .includeDir(relativeToParent(outDir))
                .getProductsProvider()
                .build();
    }

    private File prepareDir(String dirName) {
        final File dir = dir(dirName);
        dir.mkdirs();

        return dir;
    }

}
