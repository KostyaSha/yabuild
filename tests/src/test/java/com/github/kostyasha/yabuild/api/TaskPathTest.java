package com.github.kostyasha.yabuild.api;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.File;
import java.io.PrintStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class TaskPathTest {
    @ParameterizedTest
    @MethodSource("provideParameters")
    void parse(String input, String expectedPath, String expectTaskName) {
        final TaskPath parse = TaskPath.parse(input);
        assertThat(parse.getPath()).isEqualTo(expectedPath);
        assertThat(parse.getTaskName()).isEqualTo(expectTaskName);
    }

    private static Stream<Arguments> provideParameters() {
        return Stream.of(
                Arguments.of("task", "", "task"),
                Arguments.of("//./:task", "//", "task"),
                Arguments.of("//../:task", null, "task"),
                Arguments.of("//./path:task", "//path", "task"),
                Arguments.of("//root/../path:task", "//path", "task"),
                Arguments.of("//root/./path:task", "//root/path", "task")
        );
    }

    @ParameterizedTest
    @MethodSource("provideWithTaskParentParameters")
    void parseWithTaskParent(String parentPath,
                             String input,
                             String expectedPath, String expectTaskName) {
        final TaskParent taskParent = new TestTaskParent(parentPath);

        final TaskPath parse = TaskPath.parse(taskParent, input);
        assertThat(parse.getPath()).isEqualTo(expectedPath);
        assertThat(parse.getTaskName()).isEqualTo(expectTaskName);
    }

    private static Stream<Arguments> provideWithTaskParentParameters() {
        return Stream.of(
                Arguments.of("", "task", "", "task"),
                Arguments.of("", "//./:task", "//", "task"),
                Arguments.of("", "//../:task", null, "task"),
                Arguments.of("", "//./path:task", "//path", "task"),
                Arguments.of("", "//root/../path:task", "//path", "task"),
                Arguments.of("", "//root/./path:task", "//root/path", "task"),

                Arguments.of("//", "task", "//", "task"),
                Arguments.of("//", "//./:task", "//", "task"),
                Arguments.of("//", "//../:task", null, "task"),
                Arguments.of("//", "//./path:task", "//path", "task"),
                Arguments.of("//", "//root/../path:task", "//path", "task"),
                Arguments.of("//", "//root/./path:task", "//root/path", "task"),


                Arguments.of("//module", "task", "//module", "task"),
                Arguments.of("//module", "//./:task", "//", "task"),
                Arguments.of("//module", "//../:task", null, "task"),
                Arguments.of("//module", "//./path:task", "//path", "task"),
                Arguments.of("//module", "//root/../path:task", "//path", "task"),
                Arguments.of("//module", "//root/./path:task", "//root/path", "task"),

                Arguments.of("//module", "task", "//module", "task"),
                Arguments.of("//module", "./:task", "//module", "task"),
                Arguments.of("//module", "../:task", "//", "task"),
                Arguments.of("//module", "./path:task", "//module/path", "task"),
                Arguments.of("//module", "root/../path:task", "//module/path", "task"),
                Arguments.of("//module", "root/./path:task", "//module/root/path", "task")

        );
    }

    private static class TestTaskParent implements TaskParent {
        private final String parentPath;

        public TestTaskParent(String parentPath) {
            this.parentPath = parentPath;
        }

        @Override
        public TaskParent getParent() {
            return null;
        }

        @Override
        public void log(Object... strings) {

        }

        @Override
        public void logln(Object... strings) {

        }

        @Override
        public PrintStream getPrintStream() {
            return null;
        }

        @Override
        public File file(String fileName) {
            return null;
        }

        @Override
        public File dir(String fileName) {
            return null;
        }

        @Override
        public String getPath() {
            return "";
        }

        @Override
        public String getFullPath() {
            return parentPath;
        }

        @Override
        public String resolveTaskId(AbstractTask task, String id) {
            return task.getTaskName();
        }
    }
}