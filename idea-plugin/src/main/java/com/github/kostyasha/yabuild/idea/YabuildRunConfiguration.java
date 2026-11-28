package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.Executor;
import com.intellij.execution.configuration.EnvironmentVariablesComponent;
import com.intellij.execution.configuration.EnvironmentVariablesData;
import com.intellij.execution.configurations.CommandLineState;
import com.intellij.execution.configurations.ConfigurationFactory;
import com.intellij.execution.configurations.ModuleRunProfile;
import com.intellij.execution.configurations.RunConfigurationBase;
import com.intellij.execution.configurations.RunConfigurationOptions;
import com.intellij.execution.configurations.RunProfileState;
import com.intellij.execution.configurations.RuntimeConfigurationError;
import com.intellij.execution.executors.DefaultDebugExecutor;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.execution.ui.DefaultJreSelector;
import com.intellij.execution.ui.JrePathEditor;
import com.intellij.ide.impl.TrustedProjects;
import com.intellij.openapi.components.PathMacroManager;
import com.intellij.openapi.fileChooser.FileChooserDescriptorFactory;
import com.intellij.openapi.options.SettingsEditor;
import com.intellij.openapi.project.Project;
import com.intellij.openapi.projectRoots.ProjectJdkTable;
import com.intellij.openapi.roots.ProjectRootManager;
import com.intellij.openapi.ui.TextFieldWithBrowseButton;
import com.intellij.openapi.util.InvalidDataException;
import com.intellij.openapi.util.JDOMExternalizerUtil;
import com.intellij.openapi.util.SystemInfo;
import com.intellij.psi.search.GlobalSearchScope;
import com.intellij.ui.RawCommandLineEditor;
import com.intellij.util.EnvironmentUtil;
import com.intellij.util.execution.ParametersListUtil;
import com.intellij.util.ui.FormBuilder;
import org.jdom.Element;
import org.jetbrains.annotations.NotNull;

import javax.swing.JComponent;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Objects;

final class YabuildRunConfiguration extends RunConfigurationBase<RunConfigurationOptions> implements ModuleRunProfile {
    private String projectDirectory = "";
    private String tasks = "";
    private String arguments = "";
    private String vmOptions = "";
    private String jdk = "";
    private EnvironmentVariablesData environment = EnvironmentVariablesData.DEFAULT;

    YabuildRunConfiguration(Project project, ConfigurationFactory factory) {
        super(project, factory, "YABuild");
    }

    void setTarget(Path root, String task) {
        projectDirectory = PathMacroManager.getInstance(getProject()).collapsePath(root.toString(), false);
        tasks = ParametersListUtil.join(task);
    }

    @Override
    public @NotNull SettingsEditor<YabuildRunConfiguration> getConfigurationEditor() {
        return new Editor(getProject());
    }

    @Override
    public void readExternal(@NotNull Element element) throws InvalidDataException {
        super.readExternal(element);
        projectDirectory = JDOMExternalizerUtil.readField(element, "projectDirectory", "");
        tasks = JDOMExternalizerUtil.readField(element, "tasks", "");
        arguments = JDOMExternalizerUtil.readField(element, "arguments", "");
        vmOptions = JDOMExternalizerUtil.readField(element, "vmOptions", "");
        jdk = JDOMExternalizerUtil.readField(element, "jdk", "");
        environment = EnvironmentVariablesData.readExternal(element);
    }

    @Override
    public void writeExternal(@NotNull Element element) {
        super.writeExternal(element);
        JDOMExternalizerUtil.writeField(element, "projectDirectory", projectDirectory, "");
        JDOMExternalizerUtil.writeField(element, "tasks", tasks, "");
        JDOMExternalizerUtil.writeField(element, "arguments", arguments, "");
        JDOMExternalizerUtil.writeField(element, "vmOptions", vmOptions, "");
        JDOMExternalizerUtil.writeField(element, "jdk", jdk, "");
        environment.writeExternal(element);
    }

    @Override
    public void checkConfiguration() throws RuntimeConfigurationError {
        var root = projectDirectory();
        if (!Files.isDirectory(root)) throw new RuntimeConfigurationError("YABuild project directory does not exist: " + root);
        taskPaths();
        cliArguments();
        javaHome();
    }

    Path projectDirectory() throws RuntimeConfigurationError {
        String base = getProject().getBasePath();
        String location = projectDirectory.isBlank() ? base : expandPath(projectDirectory);
        if (location == null || location.isBlank()) throw new RuntimeConfigurationError("Select a YABuild project directory");
        try {
            var path = Path.of(location);
            if (path.isAbsolute()) return path.normalize();
            if (base != null) return Path.of(base).resolve(path).normalize();
        } catch (InvalidPathException ignored) {
            // Report an invalid path through the run configuration editor.
        }
        throw new RuntimeConfigurationError("Invalid YABuild project directory: " + location);
    }

    String modulePath() {
        try {
            var paths = taskPaths();
            String first = paths.get(0);
            String module = first.substring(2, first.indexOf(':'));
            return paths.stream().allMatch(path -> path.substring(2, path.indexOf(':')).equals(module)) ? module : "";
        } catch (RuntimeConfigurationError ignored) {
            return ""; // Keep incomplete configurations accessible from the project root.
        }
    }

    private List<String> taskPaths() throws RuntimeConfigurationError {
        var paths = ParametersListUtil.parse(tasks);
        if (paths.isEmpty()) throw new RuntimeConfigurationError("Enter at least one task path, for example //:build");
        for (String path : paths) {
            int colon = path.indexOf(':', 2);
            if (!path.startsWith("//") || colon < 0 || colon == path.length() - 1 || path.indexOf(':', colon + 1) >= 0) {
                throw new RuntimeConfigurationError("Use a full YABuild task path: " + path);
            }
        }
        return paths;
    }

    private List<String> cliArguments() throws RuntimeConfigurationError {
        var args = ParametersListUtil.parse(expandPath(arguments));
        for (String arg : args) {
            if (arg.equals("--") || arg.equals("-p") || arg.startsWith("-p=")
                    || arg.equals("--projectPath") || arg.startsWith("--projectPath=")
                    || arg.equals("--events-file") || arg.startsWith("--events-file=")) {
                throw new RuntimeConfigurationError("IDEA sets the project directory and the build event file");
            }
        }
        return args;
    }

    private String javaHome() throws RuntimeConfigurationError {
        var sdk = jdk.isBlank()
                ? ProjectRootManager.getInstance(getProject()).getProjectSdk()
                : ProjectJdkTable.getInstance(getProject()).findJdk(jdk);
        if (sdk == null && jdk.isBlank()) return null;
        String home = sdk == null ? expandPath(jdk) : sdk.getHomePath();
        if (home != null) {
            try {
                if (Files.isRegularFile(Path.of(home, "bin", SystemInfo.isWindows ? "java.exe" : "java"))) return home;
            } catch (InvalidPathException ignored) {
                // The selected SDK name may refer to a JDK installed on another machine.
            }
        }
        throw new RuntimeConfigurationError("Select a JDK with a Java executable");
    }

    private String expandPath(String value) {
        return PathMacroManager.getInstance(getProject()).expandPath(value);
    }

    @Override
    public boolean excludeCompileBeforeLaunchOption() {
        return true;
    }

    @Override
    public boolean isExcludeCompileBeforeLaunchOption() {
        return true;
    }

    @Override
    public boolean isBuildBeforeLaunchAddedByDefault() {
        return false;
    }

    @Override
    public GlobalSearchScope getSearchScope() {
        return GlobalSearchScope.allScope(getProject());
    }

    @Override
    public RunProfileState getState(@NotNull Executor executor, @NotNull ExecutionEnvironment execution)
            throws ExecutionException {
        Project project = getProject();
        if (!TrustedProjects.isTrusted(project)) throw new ExecutionException("Trust this project in IDEA to run YABuild");
        try {
            Path root = projectDirectory();
            var paths = taskPaths();
            var variables = new LinkedHashMap<>(environment.getEnvs());
            EnvironmentUtil.inlineParentOccurrences(variables);
            variables.replaceAll((key, value) -> expandPath(value));
            var options = new BuildProcess.RunOptions(javaHome(), ParametersListUtil.parse(expandPath(vmOptions)),
                    cliArguments(), environment.with(variables));
            String title = getName();
            if (DefaultDebugExecutor.EXECUTOR_ID.equals(executor.getId())) {
                var profile = new TaskDebugProfile(root, title, paths, null, false, List.of(), project, null, options);
                return profile.getState(executor, execution);
            }
            return new CommandLineState(execution) {
                @Override
                protected @NotNull ProcessHandler startProcess() throws ExecutionException {
                    return BuildProcess.startInIde(project, root, title, paths, null, false, List.of(), null, options);
                }
            };
        } catch (RuntimeConfigurationError e) {
            throw new ExecutionException(e.getMessage());
        }
    }

    private static final class Editor extends SettingsEditor<YabuildRunConfiguration> {
        private final TextFieldWithBrowseButton directory = new TextFieldWithBrowseButton();
        private final RawCommandLineEditor tasks = new RawCommandLineEditor().withMonospaced(true);
        private final RawCommandLineEditor arguments = new RawCommandLineEditor().withMonospaced(true);
        private final RawCommandLineEditor vmOptions = new RawCommandLineEditor().withMonospaced(true);
        private final JrePathEditor jdk;
        private final EnvironmentVariablesComponent environment = new EnvironmentVariablesComponent();
        private final JComponent panel;

        Editor(Project project) {
            directory.addBrowseFolderListener(project, FileChooserDescriptorFactory.singleDir().withTitle("YABuild Project Directory"));
            tasks.getTextField().setToolTipText("One or more full task paths, for example //:build //core:jar");
            arguments.getTextField().setToolTipText("Arguments to yabuild build, for example --jobs 4 --explain");
            jdk = new JrePathEditor(DefaultJreSelector.projectSdk(project), project);
            jdk.setText("JDK");
            panel = FormBuilder.createFormBuilder()
                    .addLabeledComponent("YABuild project directory", directory)
                    .addLabeledComponent("Tasks", tasks)
                    .addLabeledComponent("CLI arguments", arguments)
                    .addComponent(jdk)
                    .addLabeledComponent("VM options", vmOptions)
                    .addComponent(environment)
                    .getPanel();
        }

        @Override
        protected void resetEditorFrom(@NotNull YabuildRunConfiguration configuration) {
            directory.setText(configuration.projectDirectory.isBlank()
                    ? "$PROJECT_DIR$" : configuration.projectDirectory);
            tasks.setText(configuration.tasks);
            arguments.setText(configuration.arguments);
            vmOptions.setText(configuration.vmOptions);
            jdk.setPathOrName(configuration.jdk, !configuration.jdk.isBlank());
            environment.setEnvData(configuration.environment);
        }

        @Override
        protected void applyEditorTo(@NotNull YabuildRunConfiguration configuration) {
            configuration.projectDirectory = directory.getText().strip();
            configuration.tasks = tasks.getText();
            configuration.arguments = arguments.getText();
            configuration.vmOptions = vmOptions.getText();
            configuration.jdk = jdk.isAlternativeJreSelected() ? Objects.toString(jdk.getJrePathOrName(), "") : "";
            configuration.environment = environment.getEnvData();
        }

        @Override
        protected @NotNull JComponent createEditor() {
            return panel;
        }
    }
}
