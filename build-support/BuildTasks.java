package selfbuild;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Output;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.utils.ArchiveUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

public final class BuildTasks {
    private BuildTasks() {}

    public abstract static class LocalTask extends AbstractTask {
        @Override
        public boolean isAlwaysRun() {
            return true;
        }

        @Override
        public final void doBuild() throws YABuildException, InterruptedException {
            try {
                build();
            } catch (IOException e) {
                throw new YABuildException(e);
            }
        }

        abstract void build() throws IOException, YABuildException, InterruptedException;

        final Path projectDir() {
            return getModule().getProject().getProjectDir().toPath().toAbsolutePath().normalize();
        }

        final Path moduleDir() {
            return getModule().getModuleDir().toPath().toAbsolutePath().normalize();
        }

        final Path taskProduct(String task) {
            var producer = getModule().getProject().getModuleRegistry().getTask(task);
            return ((Product) producer.getOutput()).getSrcFile().toPath();
        }

        final List<Path> externalClasspath(Path module, String scope) throws IOException {
            Path file = module.resolve("target/yabuild/" + scope + ".classpath");
            if (!Files.isRegularFile(file)) {
                throw new IOException("Missing " + file + ". Run ./mvnw -Pyabuild-bootstrap -DskipTests package");
            }
            return Arrays.stream(Files.readString(file).strip().split(Pattern.quote(File.pathSeparator)))
                    .filter(entry -> !entry.isEmpty())
                    .map(Path::of)
                    .toList();
        }

        final void exec(String tool, List<String> args) throws IOException, InterruptedException {
            String executable = File.separatorChar == '\\' ? tool + ".exe" : tool;
            var command = new ArrayList<String>();
            command.add(Path.of(System.getProperty("java.home"), "bin", executable).toString());
            command.addAll(args);
            Process process = new ProcessBuilder(command).directory(moduleDir().toFile()).inheritIO().start();
            int status = process.waitFor();
            if (status != 0) {
                throw new IOException(tool + " exited with status " + status);
            }
        }
    }

    @Task
    public static final class ModuleTest extends LocalTask {
        @Input
        public List<String> moduleJars;

        @Override
        void build() throws IOException, InterruptedException {
            Path module = moduleDir();
            Path classes = Files.createDirectories(dir("classes").toPath().toAbsolutePath());
            var libs = new ArrayList<Path>();
            libs.add(taskProduct(getModule().getPath() + ":jar"));
            moduleJars.stream().map(this::taskProduct).forEach(libs::add);
            libs.addAll(externalClasspath(module, "test"));

            var args = javacArgs(classes, libs);
            var scope = getModule().sourceScope("test");
            for (String path : scope.getJava()) {
                addSources(args, module.resolve(path), ".java");
            }
            exec("javac", args);

            libs.addAll(0, scope.getResources().stream().map(module::resolve).toList());
            libs.add(0, classes);
            exec("java", List.of("-ea", "-cp", classpath(libs),
                    projectDir().resolve("build-support/RunTests.java").toString(), classes.toString()));
        }
    }

    @Task
    public static final class Docs extends LocalTask {
        @Output
        public Product archive;

        @Override
        void build() throws IOException, YABuildException {
            Path root = projectDir();
            File output = file("yabuild-docs.zip");
            var sources = new ArrayList<>(files(root.resolve("docs")));
            sources.add(root.resolve("README.md"));
            sources.add(root.resolve("LICENSE"));
            var products = sources.stream()
                    .map(path -> Product.newProduct(path.toFile(),
                            root.relativize(path).toString().replace(File.separatorChar, '/')))
                    .toList();
            ArchiveUtils.zip(products, output);
            archive = Product.newProduct(output).fingerprint();
        }
    }

    @Task
    public static final class Distribution extends LocalTask {
        @Input
        public List<String> moduleJars;

        @Override
        void build() throws IOException {
            Path dist = Files.createDirectories(projectDir().resolve("target/yabuild/dist"));
            var jars = moduleJars.stream().map(this::taskProduct).toList();

            for (Path jar : jars) {
                copyToDist(jar, dist);
            }
            copyToDist(taskProduct("//:docs"), dist);
            copyToDist(taskProduct("//:fatJar"), dist);
            logln("Distribution: " + dist);
        }

        private void copyToDist(Path input, Path dist) throws IOException {
            Files.copy(input, dist.resolve(input.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static ArrayList<String> javacArgs(Path classes, List<Path> libs) {
        return new ArrayList<>(List.of("--release", "17", "-encoding", "UTF-8", "-g", "-proc:none",
                "-classpath", classpath(libs), "-d", classes.toString()));
    }

    private static String classpath(List<Path> libs) {
        return String.join(File.pathSeparator, libs.stream().map(Path::toString).toList());
    }

    private static void addSources(List<String> args, Path directory, String extension) throws IOException {
        files(directory).stream().map(Path::toString).filter(name -> name.endsWith(extension)).forEach(args::add);
    }

    private static List<Path> files(Path directory) throws IOException {
        if (!Files.isDirectory(directory)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(Files::isRegularFile).sorted().toList();
        }
    }
}
