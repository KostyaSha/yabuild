package com.github.kostyasha.yabuild.tasks.java;

import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.OsUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static com.github.kostyasha.yabuild.api.io.ProductsBuilder.newProductsBuilder;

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
        }
    }

    private void build() throws IOException, YABuildException, InterruptedException {
        logln("Compiling " + sources.get().size(), " classes...");

        final File srcDir = prepareDir("srcs");
        final File outDir = prepareDir("out");
        final var options = new ArrayList<String>();
        if (targetLevel != null) {
            options.addAll(List.of("-target", targetLevel));
        }
        if (sourceLevel != null) {
            options.addAll(List.of("-source", sourceLevel));
        }
        if (libs != null && !libs.get().isEmpty()) {
            String classpath = libs.get().stream().map(Product::getSrc).collect(Collectors.joining(File.pathSeparator));
            options.addAll(List.of("-classpath", classpath));
        }
        options.addAll(List.of("-sourcepath", srcDir.getAbsolutePath()));
        compile(dir("."), new File(javaHome), outDir, options,
                sources.get().stream().map(Product::getSrc).toList());

        products = newProductsBuilder(this)
                .includeDir(relativeToParent(outDir))
                .getProductsProvider()
                .build();
    }

    public static void compile(File directory, File javaHome, File output, List<String> options, List<String> sources)
            throws IOException, InterruptedException {
        var args = new ArrayList<>(List.of("-encoding", "UTF-8", "-d", output.getAbsolutePath()));
        args.addAll(options);
        args.addAll(sources);

        File argsFile = new File(output.getAbsoluteFile().getParentFile(), "javac.args");
        Files.write(argsFile.toPath(), args.stream().map(JavacTask::quoteArgument).toList(), Charset.defaultCharset());
        String executable = File.separatorChar == '\\' ? "javac.exe" : "javac";
        OsUtils.execCmd(directory, new File(javaHome, "bin/" + executable).getPath(),
                "@" + argsFile.getAbsolutePath());
    }

    private static String quoteArgument(String value) {
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private File prepareDir(String dirName) {
        final File dir = dir(dirName);
        dir.mkdirs();

        return dir;
    }

}
