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
import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.progress.ProcessCanceledException;
import com.intellij.psi.search.GlobalSearchScope;
import org.jetbrains.annotations.NotNull;

import javax.swing.Icon;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

record TaskDebugProfile(Path directory, String task, Integer jobs, boolean explain, List<String> alwaysRun,
                        com.intellij.openapi.project.Project project,
                        BuildSession.TaskActions actions)
        implements ModuleRunProfile {
    @Override
    public String getName() {
        return "YABuild " + task;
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
            var session = new BuildSession(project, directory, getName(), false, actions);
            BuildProcess build;
            try {
                build = BuildProcess.create(directory, task, jobs, explain, session, agent, List.of(), alwaysRun, null);
            } catch (IOException | ExecutionException e) {
                session.abort(e.toString());
                throw new ExecutionException(e);
            }

            // The debugger owns startNotify. Drain structured events independently for Build View.
            ApplicationManager.getApplication().executeOnPooledThread(() -> {
                try (build) {
                    build.await(project::isDisposed);
                } catch (ProcessCanceledException e) {
                    session.abort(null);
                } catch (Exception e) {
                    session.abort(e.toString());
                }
            });
            return build.process;
        }
    }
}
