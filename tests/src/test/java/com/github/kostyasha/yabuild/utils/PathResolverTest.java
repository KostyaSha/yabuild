package com.github.kostyasha.yabuild.utils;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

public class PathResolverTest {

    @ParameterizedTest(name = "{0} => {1}")
    @MethodSource("provideAbs")
    public void normalizeToAbsolutePath(String input, String expected) {
        assertThat(TaskPathResolver.normalizeToAbsolutePath(input))
                .isEqualTo(expected);
    }

    private static Stream<Arguments> provideAbs() {
        return Stream.of(
                Arguments.of("//", "//"),
                Arguments.of("path", "//path"),
                Arguments.of("path/", "//path"),
                Arguments.of("path//", "//path")
        );
    }

    @ParameterizedTest(name = "{0} => {1}")
    @MethodSource("provideParameters")
    public void normalizePath(String input, String expected) {
        assertThat(TaskPathResolver.normalizePath(input))
                .isEqualTo(expected);
    }

    private static Stream<Arguments> provideParameters() {
        return Stream.of(
                Arguments.of("//", "//"),
                Arguments.of("///", "//"),
                Arguments.of("////", "//"),
                Arguments.of("/////", "//"),
                Arguments.of("//./", "//"),
                Arguments.of("/./", "//"),
                Arguments.of("//../", null),
                Arguments.of("//./path", "//path"),
                Arguments.of("//root/../path", "//path"),
                Arguments.of("//root/./path", "//root/path"),

                Arguments.of("./path", "path"),
                Arguments.of("path/", "path"),
                Arguments.of("path//", "path"),
                Arguments.of("root/../path", "path"),
                Arguments.of("root/./path", "root/path")
        );
    }

    @ParameterizedTest(name = "{0} => {1}")
    @MethodSource("provideParent")
    public void getParentPath(String input, String expected) {
        assertThat(TaskPathResolver.getParentPath(input))
                .isEqualTo(expected);
    }

    private static Stream<Arguments> provideParent() {
        return Stream.of(
                Arguments.of("//", null),
                Arguments.of("//path/a/", "//path"),
                Arguments.of("//path/a/b/c", "//path/a/b")
        );
    }
}