package com.github.kostyasha.yabuild.idea;

import com.intellij.execution.ExecutionException;
import com.intellij.execution.Executor;
import com.intellij.execution.configurations.CommandLineState;
import com.intellij.execution.configurations.ModuleRunProfile;
import com.intellij.execution.configurations.RemoteConnection;
import com.intellij.execution.configurations.RemoteConnectionCreator;
import com.intellij.execution.configurations.RunProfileState;
import com.intellij.execution.process.ProcessHandler;
import com.intellij.execution.runners.ExecutionEnvironment;
import com.intellij.icons.AllIcons;
import com.intellij.openapi.project.Project;
import com.intellij.psi.search.GlobalSearchScope;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import java.nio.file.Path;
import java.util.List;

record TaskDebugProfile(Path directory, String name, List<String> tasks, Integer jobs, boolean explain, List<String> alwaysRun,
                        Project project, BuildSession.TaskActions actions, BuildProcess.RunOptions options)
        implements ModuleRunProfile {
    TaskDebugProfile(Path directory, String task, Integer jobs, boolean explain, List<String> alwaysRun,
                     Project project, BuildSession.TaskActions actions) {
        this(directory, "YABuild " + task, List.of(task), jobs, explain, alwaysRun, project, actions, BuildProcess.RunOptions.DEFAULT);
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public Icon getIcon() {
        return AllIcons.Toolwindows.ToolWindowBuild;
    }

    @Override
    public GlobalSearchScope getSearchScope() {
        return GlobalSearchScope.allScope(project);
    }

    @Override
    public RunProfileState getState(@NotNull Executor executor, @NotNull ExecutionEnvironment environment) {
        return new DebugState(environment);
    }

    private final class DebugState extends CommandLineState implements RemoteConnectionCreator {
        // IDEA opens a local listener and fills in the allocated port before calling startProcess.
        private final RemoteConnection connection = new RemoteConnection(true, "127.0.0.1", "0", true);

        DebugState(ExecutionEnvironment environment) {
            super(environment);
        }

        @Override
        public RemoteConnection createRemoteConnection(ExecutionEnvironment environment) {
            return connection;
        }

        @Override
        public boolean isPollConnection() {
            return false;
        }

        @Override
        protected @NotNull ProcessHandler startProcess() throws ExecutionException {
            String agent = "-agentlib:jdwp=transport=dt_socket,server=n,suspend=y,address=127.0.0.1:"
                    + connection.getApplicationAddress();
            return BuildProcess.startInIde(project, directory, name, tasks, jobs, explain, alwaysRun,
                    actions, options.withVmOption(agent));
        }
    }
}
