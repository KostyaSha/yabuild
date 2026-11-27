package com.github.kostyasha.yabuild.commands;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ForceRerunTest {
    @TempDir Path root;

    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void forcesOnlyMarkedTasksAndCachesTheirNewResults(int jobs) throws Exception {
        Files.createDirectory(root.resolve("sub"));
        Files.writeString(root.resolve("yabuild_project.groovy"), "includeModule('sub')");
        String counter = """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.api.Input
                import com.github.kostyasha.yabuild.dsl.Task

                @Task(version = 1)
                class Count extends AbstractTask {
                    @Input String mode = 'default'
                    void doBuild() { getModule().file(taskName + '.runs') << 'x' }
                }
                """;
        Files.writeString(root.resolve("yabuild_module.groovy"), "package first\n" + counter + """
                tasks.register('item', Count) { mode = 'initial' }
                tasks.register('other', Count) { depends('item') }
                tasks.register('all', Count) { depends('//sub:item', 'other') }
                """);
        Files.writeString(root.resolve("sub/yabuild_module.groovy"), "package second\n" + counter + """
                tasks.register('item', Count) { depends('//:item') }
                """);

        assertThat(build(jobs, "//:all")).isZero();
        assertThat(build(jobs, "--always-run", "//sub:item")).isZero();
        assertThat(root.resolve("sub/item.runs")).hasContent("xx");
        assertThat(root.resolve("item.runs")).hasContent("x");

        assertThat(build(jobs, "--always-run", "//sub:item,//:other", "--always-run", "//sub:item", "//:all")).isZero();
        assertThat(build(jobs, "--always-run", "//:other", "//:other", "//sub:item")).isZero();
        assertThat(build(jobs, "//:all")).isZero();
        assertThat(build(jobs, "--always-run", "//sub:item,//:missing")).isNotZero();
        assertThat(root.resolve("sub/item.runs")).hasContent("xxx");
        assertThat(root.resolve("other.runs")).hasContent("xxx");
        assertThat(root.resolve("item.runs")).hasContent("x");
        assertThat(root.resolve("all.runs")).hasContent("x");

        Path script = root.resolve("yabuild_module.groovy");
        Files.writeString(script, Files.readString(script).replace("'initial'", "'changed'"));
        assertThat(build(jobs, "--always-run", "//sub:item")).isZero();
        assertThat(root.resolve("sub/item.runs")).hasContent("xxxx");
        assertThat(root.resolve("item.runs")).hasContent("xx");
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 3})
    void alwaysRunsMarkedTasksOnlyWithinTheRequestedPlan(int jobs) throws Exception {
        Files.writeString(root.resolve("yabuild_module.groovy"), """
                import com.github.kostyasha.yabuild.api.AbstractTask
                import com.github.kostyasha.yabuild.dsl.Task

                @Task(version = 1)
                class Count extends AbstractTask {
                    void doBuild() { getModule().file(taskName + '.runs') << 'x' }
                }

                tasks.register('marked', Count)
                tasks.register('cached', Count)
                tasks.register('unrelated', Count)
                tasks.register('build', Count) { depends('marked', 'cached') }
                """);

        assertThat(build(jobs, "//:build")).isZero();
        assertThat(build(jobs, "--always-run", "//:marked,//:unrelated", "//:build", "//:cached")).isZero();
        assertThat(build(jobs, "//:build")).isZero();
        assertThat(root.resolve("marked.runs")).hasContent("xx");
        assertThat(root.resolve("cached.runs")).hasContent("x");
        assertThat(root.resolve("build.runs")).hasContent("x");
        assertThat(root.resolve("unrelated.runs")).doesNotExist();
    }

    private int build(int jobs, String... targets) {
        var args = new ArrayList<>(List.of("build", "-p", root.toString(), "-j", String.valueOf(jobs)));
        args.addAll(List.of(targets));
        return CLI.getCommandLine().execute(args.toArray(String[]::new));
    }
}
