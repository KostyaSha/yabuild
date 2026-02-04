package com.github.kostyasha.yabuild.plugins.module.config;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.plugins.yaml_config.ConfigurationReader;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.io.IOException;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;

class ConfigurationReaderTest {

    @Nested
    class ReadIncludes {
        @Test
        public void readIncludes() throws IOException {
            final File includesDir = getTestConfig("includes1");
            final File entryFile = new File(includesDir, "entry.yml");
            final List<String> strings = ConfigurationReader.readIncludes(entryFile, Collections.emptyList());
            assertThat(strings)
                    .containsExactlyInAnyOrder("sub2.yml", "sub1.yml", "entry.yml");
        }

        @Test
        public void readCyclic() throws IOException {
            final File includesDir = getTestConfig("includes_cyclic");
            final File entryFile = new File(includesDir, "entry.yml");

            assertThatThrownBy(() -> ConfigurationReader.readIncludes(entryFile, Collections.emptyList()))
                    .isInstanceOf(YABuildException.class)
                    .hasMessageContaining("Cyclic dependency found sub1.yml => sub2.yml => entry.yml=> sub1.yml");
        }


    }

    private static File getTestConfig(String testConfig) throws YABuildException, IOException {
        return new File("src/test/resources/config/", testConfig);
    }
}