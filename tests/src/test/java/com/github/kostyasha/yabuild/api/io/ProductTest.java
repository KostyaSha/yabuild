package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.Features;
import com.github.kostyasha.yabuild.api.TaskState;
import com.github.kostyasha.yabuild.exceptions.ProductException;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;

import static com.github.kostyasha.yabuild.api.io.Product.newProduct;
import static org.assertj.core.api.Assertions.assertThat;

public class ProductTest {

    /** The fixture was serialized by the Java engine at 195c6db. */
    @Test
    void readsFingerprintFromJavaTaskCache() throws Exception {
        try (var in = new ObjectInputStream(getClass().getResourceAsStream("/cache/state-java17.bin"))) {
            var state = (TaskState) in.readObject();
            assertThat(state.getImplementationClasses()).containsEntry("example.Helper", "previous-checksum");
            assertThat(state.getInput("mode")).isEqualTo("debug");
            var product = (Product) ((List<?>) state.getOutput()).get(0);
            assertThat(product.getDigest()).containsExactly(1, 2, 3);
            assertThat(product.getMTime()).isEqualTo(1.25);
            assertThat(product.getModifiedAt()).isNull();
        }
    }

    @Nested
    public class Changed {
        @Test
        void equal() throws IOException {
            final Product one = new Product("src", "dst");
            final Product two = one;
            assertThat(one.isChanged(two)).isFalse();
        }

        @Test
        void changedSelf(@TempDir Path tempDir) throws YABuildException, IOException {
            final File file = tempDir.resolve("one.txt").toFile();
            FileUtils.writeStringToFile(file, "a");

            final Product product1 = newProduct(file);
            // not cached yet
            assertThat(product1.getMTime()).isNull();
            assertThat(product1.getDigest()).isNull();

            // not cached version vs real = changed, because mtime was null
            assertThat(product1.isChanged()).isTrue();

            product1.fingerprint(true);

            assertThat(
                    product1.isChanged()
            ).isFalse();

            // now cached
            final Double mTime = product1.getMTime();
            assertThat(mTime).isNotNull();
            final byte[] digest = product1.getDigest();
            assertThat(digest).isNotNull();

            FileUtils.writeStringToFile(file, "ab");

            assertThat(
                    product1.isChanged()
            ).isTrue();
            assertThat(product1.getMTime())
                    .as("isChanged() shouldn't change mtime")
                    .isEqualTo(mTime);
            assertThat(product1.getDigest())
                    .as("isChanged() shouldn't change digest")
                    .isEqualTo(digest);

            assertThat(
                    product1.isChangedRefreshed()
            ).isTrue();

            final Double mTimeAfter = product1.getMTime();
            assertThat(mTimeAfter).isNotNull();
            assertThat(mTimeAfter)
                    .as("isChangedRefreshed() should change mtime")
                    .isNotEqualTo(mTime);

            final byte[] digestAfter = product1.getDigest();
            assertThat(digestAfter).isNotNull();
            assertThat(digestAfter)
                    .as("isChangedRefreshed() should change digest")
                    .isNotEqualTo(digest);
        }

        @ParameterizedTest
        @NullSource
        @ValueSource(strings = {"true", "false"})
        @ResourceLock(Resources.SYSTEM_PROPERTIES)
        void checksContentsAccordingToTheFeature(String override, @TempDir Path tempDir) throws IOException {
            String property = Features.IGNORE_MATCHING_MTIME.getPropertyName();
            String original = System.getProperty(property);
            try {
                if (override == null) System.clearProperty(property);
                else System.setProperty(property, override);
                checksContents(tempDir, !"true".equals(override));
            } finally {
                if (original == null) System.clearProperty(property);
                else System.setProperty(property, original);
            }
        }

        private void checksContents(Path tempDir, boolean reuseDigest) throws IOException {
            Path file = Files.writeString(tempDir.resolve("input.txt"), "one");
            Files.setLastModifiedTime(file, FileTime.from(Instant.parse("2025-01-01T00:00:00.123456789Z")));
            FileTime originalTime = Files.getLastModifiedTime(file);
            Product saved = newProduct(file.toFile()).fingerprint();
            assertThat(saved.getModifiedAt()).isEqualTo(originalTime.toInstant());

            var probe = new Product(file.toString(), "input.txt") {
                int reads;
                @Override
                public void refreshDigest() throws ProductException {
                    reads++;
                    super.refreshDigest();
                }
            };
            assertThat(probe.isChangedRefreshed(saved)).isFalse();
            int initialReads = reuseDigest ? 0 : 1;
            assertThat(probe.reads).isEqualTo(initialReads);

            Files.writeString(file, "two");
            Files.setLastModifiedTime(file, originalTime);
            assertThat(probe.isChangedRefreshed(saved)).isEqualTo(!reuseDigest);
            if (!reuseDigest) initialReads++;
            assertThat(probe.reads).isEqualTo(initialReads);

            Files.writeString(file, "one");
            Files.setLastModifiedTime(file, originalTime);

            var legacy = new Product(file.toString(), "input.txt")
                    .setMTime(saved.getMTime()).setDigest(saved.getDigest());
            assertThat(probe.isChangedRefreshed(legacy)).isFalse();
            assertThat(probe.reads).isEqualTo(initialReads + 1);

            var laterTime = FileTime.from(originalTime.toInstant().plusSeconds(2));
            Files.setLastModifiedTime(file, laterTime);
            assertThat(probe.isChangedRefreshed(saved)).isFalse();
            assertThat(probe.reads).isEqualTo(initialReads + 2);
            assertThat(probe.getModifiedAt()).isEqualTo(Files.getLastModifiedTime(file).toInstant());

            Files.writeString(file, "two");
            Files.setLastModifiedTime(file, laterTime);
            assertThat(probe.isChangedRefreshed(saved)).isTrue();
            assertThat(probe.reads).isEqualTo(initialReads + 3);

            Files.writeString(file, "longer");
            Files.setLastModifiedTime(file, originalTime);
            assertThat(probe.isChangedRefreshed(saved)).isTrue();
            assertThat(probe.reads).isEqualTo(initialReads + 4);
        }

        @Test
        void changed1(@TempDir Path tempDir) throws IOException, YABuildException {
            final File file1 = tempDir.resolve("one.txt").toFile();
            FileUtils.writeStringToFile(file1, "one");

            final File file2 = tempDir.resolve("two.txt").toFile();
            FileUtils.writeStringToFile(file2, "two");

            final Product product1 = newProduct(file1);
            final Product product2 = newProduct(file2);

            assertThat(product1).isNotEqualTo(product2);

            // both not cached yet
            assertThat(product1.getMTime()).isNull();
            assertThat(product1.getDigest()).isNull();

            assertThat(product2.getMTime()).isNull();
            assertThat(product2.getDigest()).isNull();

            // they are different
            assertThat(product1.isChangedRefreshed(product2)).isTrue();

            assertThat(product1.getMTime()).isNotNull();
            assertThat(product1.getDigest()).isNotNull();
            assertThat(product2.getMTime()).isNull();
            assertThat(product2.getDigest()).isNull();
        }
    }

}
