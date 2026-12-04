package com.github.kostyasha.yabuild.plugins.module.config;

import com.github.kostyasha.yabuild.plugins.yaml_config.ConfigurationUtils;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import static com.github.kostyasha.yabuild.plugins.yaml_config.ConfigurationUtils.deepResolve;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.stream.Stream;
import java.nio.file.Files;
import java.nio.file.Path;


public class ConfigurationMergeTest {

    @Test
    void loadsNamedParametersFromIncludedFiles(@TempDir Path module) throws Exception {
        Files.writeString(module.resolve("shared.yml"), """
                base:
                  options: {mode: normal, format: jar}
                """);
        var entry = Files.writeString(module.resolve("parameters.yml"), """
                #include "shared.yml"
                base:
                  options: {format: zip}
                release:
                  extends: base
                  options: {mode: release}
                """);
        assertThat(ConfigurationUtils.readProfile(entry.toFile(), "release"))
                .containsEntry("options", Map.of("mode", "release", "format", "zip"));
    }

    @Nested
    public class DeepMergeMaps {
        @Test
        public void childOverridesOnlySpecifiedKeys() {
            Map<String, Object> profiles = ConfigurationUtils.readYaml("""
                    base:
                      options: {mode: normal, format: jar}
                    debug:
                      extends: base
                      options: {mode: debug}
                    """);

            assertThat(deepResolve(profiles, "debug"))
                    .containsEntry("options", Map.of("mode", "debug", "format", "jar"));
            assertThat(deepResolve(profiles, "base"))
                    .containsEntry("options", Map.of("mode", "normal", "format", "jar"));
        }
    }

    @Nested
    public class DeepResolve {

        @Nested
        public class Str1 {
            String myStr = """
                    base:
                      key: base
                    debug:
                      extends: base
                      key: debug
                    release:
                      extends: debug
                      key: release
                    prof2:
                      extends: [base, debug, release]
                    """;

            private static Stream<Arguments> inputs() {
                return Stream.of(
                        Arguments.of("base", "base"),
                        Arguments.of("debug", "debug"),
                        Arguments.of("release", "release"),
                        Arguments.of("prof2", "release")
                );
            }

            @ParameterizedTest
            @MethodSource("inputs")
            public void testM(String profile, String value ) {
                Map<String, Object> loaded = ConfigurationUtils.readYaml(myStr);
                final Map<String, Object> base = deepResolve(loaded, profile);
                assertThat(base).containsEntry("key", value);
            }
        }
    }
}
