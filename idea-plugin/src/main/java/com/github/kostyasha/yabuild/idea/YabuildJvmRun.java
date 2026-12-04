package com.github.kostyasha.yabuild.idea;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.intellij.execution.BeforeRunTask;
import com.intellij.execution.BeforeRunTaskProvider;
import com.intellij.execution.ExecutionException;
import com.intellij.execution.ExecutionListener;
import com.intellij.execution.JavaRunConfigurationBase;
import com.intellij.execution.JavaTestConfigurationBase;
import com.intellij.execution.RunConfigurationExtension;
import com.intellij.execution.RunManagerEx;
import com.intellij.execution.application.ApplicationConfiguration;
import com.intellij.execution.configurations.JavaParameters;
import com.intellij.execution.configurations.RunConfiguration;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunnerSettings;
import com.intellij.execution.process.CapturingProcessHandler;
import com.intellij.execution.process.ProcessEvent;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.process.ProcessListener;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.execution.runners.ExecutionUtil;
import com.intellij.execution.testframework.TestSearchScope;
import com.intellij.ide.impl.TrustedProjects;
import com.intellij.openapi.actionSystem.DataContext;
import com.intellij.openapi.application.PathManager;
import com.intellij.openapi.application.ReadAction;
import com.intellij.openapi.module.ModuleManager;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.openapi.progress.util.ProgressIndicatorBase;
import com.intellij.openapi.roots.ModuleRootManager;
import com.intellij.openapi.roots.OrderEnumerator;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.util.Key;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.openapi.util.io.FileUtil;
import com.intellij.openapi.vfs.VirtualFile;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Supplies YABuild outputs to IDEA's application and JUnit runners. */
public final class YabuildJvmRun extends RunConfigurationExtension {
    // Retain the saved before-run task ID used by existing JUnit configurations.
    private static final Key<PrepareTask> PREPARE = Key.create("YABuildPrepareJUnit");
    private static final Key<Prepared> CLASSPATH = Key.create("yabuild.jvm.classpath");
    private static final Set<String> IDEA_MAKE_STEPS = Set.of("Make", "MakeProject", "MakeNoErrorCheck");
    private static final List<String> PROJECT_SCRIPTS =
            List.of("yabuild_project.kts", "yabuild_project.groovy", "yabuild_project.yaml", "yabuild_project.yml");
    private static final List<String> MODULE_SCRIPTS =
            List.of("yabuild_module.kts", "yabuild_module.groovy", "yabuild_module.yaml", "yabuild_module.yml");

    private record Source(Path root, List<String> arguments, String sdk) {}
    private record Prepared(long execution, Path directory, List<String> entries, Path suite) {}

    @Override
    public boolean isApplicableFor(@NotNull RunConfigurationBase<?> configuration) {
        return configuration instanceof JavaRunConfigurationBase java && supported(java);
    }

    @Override
    public <T extends RunConfigurationBase<?>> void updateJavaParameters(@NotNull T configuration,
            @NotNull JavaParameters parameters, RunnerSettings settings) {
        var prepared = configuration.getUserData(CLASSPATH);
        if (prepared == null || !(configuration instanceof JavaRunConfigurationBase java)) return;
        var module = java.getConfigurationModule().getModule();
        var classpath = parameters.getClassPath();
        var ideEntries = ReadAction.compute(() -> {
            var scope = java instanceof JavaTestConfigurationBase test && test.getTestSearchScope() == TestSearchScope.WHOLE_PROJECT;
            var enumerator = module == null || scope ? OrderEnumerator.orderEntries(java.getProject())
                    : OrderEnumerator.orderEntries(module).recursively();
            return enumerator.withoutSdk().classes().getPathsList().getPathList();
        });
        ideEntries.forEach(classpath::remove);
        var entries = prepared.entries();
        for (int index = entries.size() - 1; index >= 0; index--) {
            String entry = entries.get(index);
            classpath.remove(entry);
            classpath.addFirst(entry);
        }
        if (java instanceof JavaTestConfigurationBase && (parameters.getMainClass() == null
                || "com.intellij.rt.junit.JUnitStarter".equals(parameters.getMainClass()))) {
            classpath.add(PathManager.getJarPathForClass(YabuildJUnitStarter.class));
            if (prepared.suite() != null) {
                parameters.getVMParametersList().addProperty(YabuildJUnitStarter.SUITE_PROPERTY, prepared.suite().toString());
            }
            if (entries.stream().map(entry -> Path.of(entry).getFileName())
                    .noneMatch(name -> name != null && YabuildJUnitStarter.isVintageJar(name.toString()))) {
                parameters.getVMParametersList().addProperty(YabuildJUnitStarter.EXCLUDE_IMPLICIT_VINTAGE, "true");
            }
            parameters.setMainClass(YabuildJUnitStarter.class.getName());
        }
    }

    private static Path prepareSuite(JavaRunConfigurationBase configuration, Path directory, List<String> entries)
            throws IOException {
        if (!(configuration instanceof JavaTestConfigurationBase test) || !"package".equals(test.getTestType())
                || test.getTestSearchScope() != TestSearchScope.SINGLE_MODULE) return null;

        // IDEA's native single-module selector uses its own compiler output directories.
        var classes = directory.resolve("classes");
        var roots = entries.stream().map(Path::of).filter(path -> path.startsWith(classes)).map(path -> "+" + path).toList();
        if (roots.isEmpty()) throw new IOException("YABuild did not return test output directories");
        var suite = new ArrayList<String>();
        suite.add(Objects.toString(configuration.getPackage(), ""));
        suite.add("");
        suite.add("");
        suite.addAll(roots);
        return Files.write(directory.resolve("junit-suite.txt"), suite);
    }

    public static final class Listener implements ExecutionListener {
        @Override
        public void processStartScheduled(@NotNull String executor, @NotNull ExecutionEnvironment environment) {
            if (!(environment.getRunProfile() instanceof JavaRunConfigurationBase java) || !supported(java)
                    || !TrustedProjects.isTrusted(environment.getProject()) || source(java) == null) return;
            var manager = RunManagerEx.getInstanceEx(environment.getProject());
            List<BeforeRunTask> steps = new ArrayList<>();
            boolean added = false;
            var previous = manager.getBeforeRunTasks(java);
            for (var step : previous) {
                if (IDEA_MAKE_STEPS.contains(step.getProviderId().toString())) {
                    if (!added) {
                        steps.add(new PrepareTask());
                        added = true;
                    }
                } else if (step.getProviderId().equals(PREPARE)) {
                    if (!added) {
                        steps.add(step.isEnabled() ? step : new PrepareTask());
                        added = true;
                    }
                } else {
                    steps.add(step);
                }
            }
            if (!added) steps.add(new PrepareTask());
            if (!steps.equals(previous)) manager.setBeforeRunTasks(java, steps);
        }

        @Override
        public void processStarted(@NotNull String executor, @NotNull ExecutionEnvironment environment,
                                   @NotNull ProcessHandler handler) {
            var prepared = takePrepared(environment);
            if (prepared == null) return;
            handler.addProcessListener(new ProcessListener() {
                @Override public void processTerminated(@NotNull ProcessEvent event) {
                    FileUtil.delete(prepared.directory().toFile());
                }
            });
            if (handler.isProcessTerminated()) FileUtil.delete(prepared.directory().toFile());
        }

        @Override
        public void processNotStarted(@NotNull String executor, @NotNull ExecutionEnvironment environment,
                                      Throwable cause) {
            var prepared = takePrepared(environment);
            if (prepared != null) FileUtil.delete(prepared.directory().toFile());
        }
    }

    public static final class Provider extends BeforeRunTaskProvider<PrepareTask> {
        @Override public @NotNull Key<PrepareTask> getId() { return PREPARE; }
        @Override public @NotNull String getName() { return "Build with YABuild"; }
        @Override public PrepareTask createTask(@NotNull RunConfiguration configuration) {
            return configuration instanceof JavaRunConfigurationBase java && supported(java) ? new PrepareTask() : null;
        }

        @Override
        public boolean executeTask(@NotNull DataContext context, @NotNull RunConfiguration configuration,
                                   @NotNull ExecutionEnvironment environment, @NotNull PrepareTask task) {
            if (!(configuration instanceof JavaRunConfigurationBase java) || !supported(java)
                    || !TrustedProjects.isTrusted(java.getProject())) {
                return false;
            }
            Path directory = null;
            boolean retained = false;
            try {
                var source = source(java);
                if (source == null) throw new ExecutionException("Could not locate the YABuild source file");
                directory = FileUtil.createTempDirectory("yabuild-idea-run-", null, true).toPath();
                String prepare = application(java) ? "prepare-application" : "prepare-test";
                // The compiler command and its consumer use the same bundled protocol.
                var command = BuildProcess.launcher(source.root(), null, false).withParameters(
                        prepare, "--output-dir", directory.toString());
                command.addParameters(source.arguments());
                if (source.sdk() != null) {
                    var executable = Path.of(source.sdk(), "bin", SystemInfo.isWindows ? "java.exe" : "java");
                    command.setExePath(executable.toString());
                }
                var indicator = ProgressManager.getInstance().getProgressIndicator();
                var output = new CapturingProcessHandler(command).runProcessWithProgressIndicator(
                        indicator == null ? new ProgressIndicatorBase() : indicator);
                if (output.isCancelled()) return false;
                if (output.getExitCode() != 0) {
                    var details = (output.getStdout() + "\n" + output.getStderr()).strip();
                    throw new ExecutionException("YABuild could not prepare the run\n"
                            + details.substring(Math.max(0, details.length() - 4000)));
                }
                var classpath = JsonParser.parseString(Files.readString(directory.resolve("classpath.json")))
                        .getAsJsonArray().asList().stream().map(JsonElement::getAsString).toList();
                if (classpath.isEmpty()) throw new ExecutionException("YABuild returned an empty classpath");
                var suite = prepareSuite(java, directory, classpath);
                synchronized (java) {
                    if (java.getUserData(CLASSPATH) != null) {
                        throw new ExecutionException("Another execution of this configuration is being prepared");
                    }
                    java.putUserData(CLASSPATH, new Prepared(environment.getExecutionId(), directory, classpath, suite));
                }
                retained = true;
                return true;
            } catch (IOException | ExecutionException | com.google.gson.JsonParseException e) {
                ExecutionUtil.handleExecutionError(environment, new ExecutionException(e.getMessage(), e));
                return false;
            } finally {
                if (directory != null && !retained) FileUtil.delete(directory.toFile());
            }
        }
    }

    static final class PrepareTask extends BeforeRunTask<PrepareTask> {
        PrepareTask() {
            super(PREPARE);
            setEnabled(true);
        }
    }

    private static Prepared takePrepared(ExecutionEnvironment environment) {
        if (!(environment.getRunProfile() instanceof JavaRunConfigurationBase java)) return null;
        synchronized (java) {
            var prepared = java.getUserData(CLASSPATH);
            if (prepared == null || prepared.execution() != environment.getExecutionId()) return null;
            java.putUserData(CLASSPATH, null);
            return prepared;
        }
    }

    private static boolean supported(JavaRunConfigurationBase configuration) {
        return application(configuration)
                || configuration instanceof JavaTestConfigurationBase test
                && "JUnit".equals(configuration.getType().getId())
                && Set.of("class", "method", "package").contains(test.getTestType());
    }

    private static boolean application(JavaRunConfigurationBase configuration) {
        return configuration instanceof ApplicationConfiguration
                || "JetRunConfigurationType".equals(configuration.getType().getId());
    }

    private static Source source(JavaRunConfigurationBase java) {
        return ReadAction.compute(() -> {
            var configurationModule = java.getConfigurationModule();
            var module = configurationModule.getModule();
            var sdk = module == null ? ProjectRootManager.getInstance(java.getProject()).getProjectSdk()
                    : ModuleRootManager.getInstance(module).getSdk();
            String sdkHome = sdk == null ? null : sdk.getHomePath();
            if (java instanceof JavaTestConfigurationBase test && "package".equals(test.getTestType())) {
                var scope = test.getTestSearchScope();
                var sourceScope = scope.getSourceScope(java);
                if (sourceScope == null) return null;
                var modules = scope == TestSearchScope.WHOLE_PROJECT
                        ? ModuleManager.getInstance(java.getProject()).getModules() : sourceScope.getModulesToCompile();
                var directories = Arrays.stream(modules)
                        .flatMap(candidate -> Arrays.stream(ModuleRootManager.getInstance(candidate).getContentRoots()))
                        .filter(VirtualFile::isInLocalFileSystem).distinct().toList();
                var roots = directories.stream().map(directory -> root(java.getProject(), directory)).filter(Objects::nonNull)
                        .distinct().toList();
                if (roots.size() != 1) return null;
                var args = new ArrayList<String>();
                for (var directory : directories) {
                    if (!hasScript(directory, MODULE_SCRIPTS)) continue;
                    args.add("--module-dir");
                    args.add(directory.getPath());
                }
                return args.isEmpty() ? null : new Source(roots.get(0), args, sdkHome);
            }

            String className = java.getRunClass();
            if (className == null || className.isBlank()) return null;
            var type = configurationModule.findClass(className);
            var psiFile = type == null ? null : type.getContainingFile();
            var file = psiFile == null ? null : psiFile.getVirtualFile();
            if (file == null || !file.isInLocalFileSystem()) return null;
            var root = root(java.getProject(), file);
            return root == null ? null : new Source(root, List.of("--source", file.getPath()), sdkHome);
        });
    }

    private static Path root(Project project, VirtualFile source) {
        Path synced = TaskGutterProvider.buildRootFor(project, source.toNioPath().toAbsolutePath().normalize());
        if (synced != null) return synced;
        Path module = null;
        for (var directory = source.isDirectory() ? source : source.getParent();
                directory != null; directory = directory.getParent()) {
            if (hasScript(directory, PROJECT_SCRIPTS)) return directory.toNioPath();
            if (module == null && hasScript(directory, MODULE_SCRIPTS)) module = directory.toNioPath();
        }
        return module;
    }

    private static boolean hasScript(VirtualFile directory, List<String> names) {
        return names.stream().anyMatch(name -> directory.findChild(name) != null);
    }
}
