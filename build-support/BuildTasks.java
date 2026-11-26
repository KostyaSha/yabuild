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
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;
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
    public static final class ModuleJar extends LocalTask {
        @Input(required = false)
        public List<String> moduleJars = List.of();

        @Input(required = false)
        public Boolean kotlin = false;

        @Output
        public Product jar;

        @Override
        void build() throws IOException, YABuildException, InterruptedException {
            Path classes = Files.createDirectories(dir("classes").toPath().toAbsolutePath());
            var module = moduleDir();
            var libs = new ArrayList<Path>();
            moduleJars.stream().map(this::taskProduct).forEach(libs::add);
            libs.addAll(externalClasspath(module, "runtime"));

            if (kotlin) {
                var compilerClasspath = externalClasspath(projectDir().resolve("kotlin-dsl"), "runtime");
                var args = new ArrayList<>(List.of("-cp", classpath(compilerClasspath),
                        "org.jetbrains.kotlin.cli.jvm.K2JVMCompiler", "-Xjdk-release=17", "-no-stdlib", "-no-reflect",
                        "-module-name", getModule().getName(), "-classpath", classpath(libs), "-d", classes.toString()));
                if (getModule().getName().equals("core")) {
                    args.add("-Xjvm-default=all");
                }
                addSources(args, module.resolve("src/main/kotlin"), ".kt");
                exec("java", args);
            } else {
                var args = javacArgs(classes, libs);
                addSources(args, module.resolve("src/main/java"), ".java");
                exec("javac", args);
            }
            Path resources = module.resolve("src/main/resources");
            for (Path resource : files(resources)) {
                Path dest = classes.resolve(resources.relativize(resource));
                Files.createDirectories(dest.getParent());
                Files.copy(resource, dest, StandardCopyOption.REPLACE_EXISTING);
            }
            File output = file(getModule().getName() + ".jar").getAbsoluteFile();
            exec("jar", List.of("--create", "--file", output.getPath(), "-C", classes.toString(), "."));
            jar = Product.newProduct(output).fingerprint();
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
            addSources(args, module.resolve("src/test/java"), ".java");
            exec("javac", args);

            libs.add(0, module.resolve("src/test/resources"));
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
            Path runnable = file("yabuild.jar").toPath();
            var jars = moduleJars.stream().map(this::taskProduct).toList();
            var inputs = new ArrayList<>(jars);
            inputs.addAll(externalClasspath(projectDir().resolve("extensions"), "runtime"));
            assemble(runnable, inputs);

            for (Path jar : jars) {
                copyToDist(jar, dist);
            }
            copyToDist(taskProduct("//:docs"), dist);
            copyToDist(runnable, dist);
            logln("Distribution: " + dist);
        }

        private void copyToDist(Path input, Path dist) throws IOException {
            Files.copy(input, dist.resolve(input.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        }

        private void assemble(Path target, List<Path> jars) throws IOException {
            var manifest = new Manifest();
            var attributes = manifest.getMainAttributes();
            attributes.put(Attributes.Name.MANIFEST_VERSION, "1.0");
            attributes.put(Attributes.Name.MAIN_CLASS, "com.github.kostyasha.yabuild.commands.CLI");
            attributes.putValue("Multi-Release", "true");

            Set<String> written = new HashSet<>();
            Map<String, Set<String>> services = new LinkedHashMap<>();
            try (var out = new JarOutputStream(Files.newOutputStream(target), manifest)) {
                for (Path jar : jars) {
                    try (var in = new JarFile(jar.toFile())) {
                        for (JarEntry entry : in.stream().toList()) {
                            String name = entry.getName();
                            if (entry.isDirectory() || skipEntry(name)) {
                                continue;
                            }
                            try (var bytes = in.getInputStream(entry)) {
                                if (name.startsWith("META-INF/services/") || name.startsWith("META-INF/yabuild/")) {
                                    var providers = services.computeIfAbsent(name, ignored -> new LinkedHashSet<>());
                                    new String(bytes.readAllBytes(), StandardCharsets.UTF_8).lines()
                                            .map(String::strip).filter(line -> !line.isEmpty()).forEach(providers::add);
                                } else if (written.add(name)) {
                                    out.putNextEntry(new JarEntry(name));
                                    bytes.transferTo(out);
                                    out.closeEntry();
                                }
                            }
                        }
                    } catch (IOException e) {
                        throw new IOException("Cannot merge " + jar, e);
                    }
                }
                for (var service : services.entrySet()) {
                    out.putNextEntry(new JarEntry(service.getKey()));
                    out.write((String.join("\n", service.getValue()) + "\n").getBytes(StandardCharsets.UTF_8));
                    out.closeEntry();
                }
            }
        }

        private boolean skipEntry(String name) {
            return name.equals(JarFile.MANIFEST_NAME) || name.equals("META-INF/INDEX.LIST")
                    || name.equals("module-info.class") || name.matches("META-INF/versions/[^/]+/module-info\\.class")
                    || name.matches("(?i)META-INF/[^/]+\\.(SF|RSA|DSA|EC)");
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
