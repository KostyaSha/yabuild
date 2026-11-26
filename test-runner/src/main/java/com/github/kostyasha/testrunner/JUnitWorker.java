package com.github.kostyasha.testrunner;

import org.junit.platform.engine.FilterResult;
import org.junit.platform.engine.UniqueId;
import org.junit.platform.engine.support.descriptor.ClassSource;
import org.junit.platform.launcher.EngineFilter;
import org.junit.platform.launcher.PostDiscoveryFilter;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;
import org.junit.platform.launcher.listeners.SummaryGeneratingListener;

import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.platform.engine.discovery.ClassNameFilter.includeClassNamePatterns;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClasspathRoots;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectUniqueId;

/** JUnit Platform adapter running with the application's test dependencies. */
public final class JUnitWorker {
    private JUnitWorker() {}

    public static void main(String[] args) throws IOException {
        var request = LauncherDiscoveryRequestBuilder.request()
                .filters(includeClassNamePatterns(".*"));
        var roots = selectClasspathRoots(Set.of(Path.of(args[1])));
        if (args[0].equals("run-selected")) {
            UniqueId selected = UniqueId.parse(Files.readString(Path.of(args[4])).strip());
            request.selectors(selectUniqueId(selected.toString()))
                    .filters(EngineFilter.includeEngines(selected.getEngineId().orElseThrow()),
                            (PostDiscoveryFilter) descriptor -> {
                                UniqueId id = descriptor.getUniqueId();
                                // Keep the ancestors needed to generate parameterized and dynamic tests.
                                return FilterResult.includedIf(selected.hasPrefix(id)
                                        && (!id.equals(selected) || descriptor.isTest()));
                            });
        } else if (args.length == 5) {
            var selectors = Files.readAllLines(Path.of(args[4])).stream().map(UniqueId::parse).toList();
            var engines = selectors.stream().map(id -> id.getEngineId().orElseThrow()).distinct().toList();
            request.filters(EngineFilter.includeEngines(engines));
            if (selectors.stream().anyMatch(id -> id.getSegments().size() == 1)) {
                request.selectors(roots).filters((PostDiscoveryFilter) descriptor -> {
                    UniqueId id = descriptor.getUniqueId();
                    return FilterResult.includedIf(selectors.stream()
                            .anyMatch(selected -> id.hasPrefix(selected) || selected.hasPrefix(id)));
                });
            } else {
                request.selectors(selectors.stream().map(id -> selectUniqueId(id.toString())).toList());
            }
        } else {
            request.selectors(roots);
        }
        if (args[0].equals("discover")) {
            try (var session = LauncherFactory.openSession()) {
                Files.write(Path.of(args[2]), partitions(session.getLauncher().discover(request.build())));
            }
            return;
        }
        request.configurationParameter("junit.platform.output.capture.stdout", "false")
                .configurationParameter("junit.platform.output.capture.stderr", "false");
        if (!args[2].isEmpty()) {
            String parallelism = args[2];
            request.configurationParameter("junit.jupiter.execution.parallel.enabled", "true")
                    .configurationParameter("junit.jupiter.execution.parallel.mode.default", "concurrent")
                    .configurationParameter("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
                    .configurationParameter("junit.jupiter.execution.parallel.config.strategy", "fixed")
                    .configurationParameter("junit.jupiter.execution.parallel.config.fixed.parallelism", parallelism)
                    .configurationParameter("junit.jupiter.execution.parallel.config.fixed.max-pool-size", parallelism);
        }
        var summary = new SummaryGeneratingListener();
        var listener = new JUnitEventListener(Path.of(System.getProperty(ForkedTestRunner.EVENT_FILE_PROPERTY)));
        var stdout = System.out;
        var stderr = System.err;
        listener.captureOutput();
        try (var session = LauncherFactory.openSession()) {
            session.getLauncher().execute(request.build(), listener, summary);
        } finally {
            System.setOut(stdout);
            System.setErr(stderr);
        }
        var result = summary.getSummary();
        var writer = new PrintWriter(System.out, true);
        // Separate the summary from test output that ended without a newline.
        writer.println();
        result.printFailuresTo(writer);
        result.printTo(writer);
        Files.writeString(Path.of(args[3]), result.getTestsFoundCount() + " " + result.getTestsSucceededCount()
                + " " + result.getTestsFailedCount() + " " + result.getTestsSkippedCount()
                + " " + result.getTestsAbortedCount() + " " + result.getTotalFailureCount());
        if (result.getTotalFailureCount() > 0) System.exit(1);
        if (result.getTestsFoundCount() == 0) {
            if (args.length < 5) System.err.println("No tests found");
            System.exit(2);
        }
    }

    private static List<String> partitions(TestPlan plan) {
        var selectors = new ArrayList<String>();
        for (var engine : plan.getRoots()) {
            var children = plan.getChildren(engine);
            if (children.isEmpty()) continue;
            // Keep class containers intact. Engines with other hierarchies run as a single unit.
            if (children.stream().allMatch(node -> node.getSource().orElse(null) instanceof ClassSource)) {
                children.stream().map(TestIdentifier::getUniqueId).forEach(selectors::add);
            } else {
                selectors.add(engine.getUniqueId());
            }
        }
        selectors.sort(String::compareTo);
        return selectors;
    }
}
