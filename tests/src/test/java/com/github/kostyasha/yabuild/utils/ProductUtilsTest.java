package com.github.kostyasha.yabuild.utils;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.Product;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.github.kostyasha.yabuild.api.io.Product.newProduct;
import static org.junit.jupiter.api.Assertions.*;
import static org.assertj.core.api.Assertions.assertThat;

class ProductUtilsTest {
    static {
        System.setProperty("java.io.tmpdir", "target");
    }

    @Test
    void explainsMetadataChangesWithIdenticalContents() {
        Product before = newProduct("file", "assets/file.txt").setDigest(new byte[]{1});
        Product after = new Product(before).setMeta("mode", "executable");
        List<String> reasons = new ArrayList<>();
        assertThat(ProductUtils.compareProducts(List.of(after), List.of(before), reasons::add))
                .isEqualTo(ChangeStatus.CHANGED);
        assertThat(reasons).containsExactly("metadata changed for 'assets/file.txt'");
    }

    @Nested
    class VerifyMetaCollision {
        @Test
        public void metaDifferent() {
            final Product a = newProduct("f", "f").setMeta("key", "one");
            final Product b = newProduct("f", "f").setMeta("key", "two");

            final IllegalStateException ex = assertThrows(IllegalStateException.class, () -> ProductUtils.verifyMetaCollision(a, b));
            assertThat(ex.getMessage()).isEqualTo("Meta collision [{key=two}, {key=one}]");
        }

        @Test
        public void metaSame() {
            final Product a = newProduct("f", "f").setMeta("key", "one");
            final Product b = newProduct("f", "f").setMeta("key", "one");
            ProductUtils.verifyMetaCollision(a, b);
        }
    }

    @Nested
    class Expand {
        @TempDir public File tempDir;

        @Test
        public void expand() throws IOException {
            File parentDir = new File(tempDir, "f");
            FileUtils.writeStringToFile(new File(parentDir, "some.txt"), "sdfsdf");
            File childDir = new File(parentDir, "child");
            FileUtils.writeStringToFile(new File(childDir, "child.txt"), "sdfsdf");
            File childDir2 = new File(childDir, "child2");
            FileUtils.writeStringToFile(new File(childDir2, "child.txt"), "sdfsdf");

            List<Product> expand = ProductUtils.expand(parentDir.getAbsolutePath());
            assertThat(expand).size().isEqualTo(3);
        }
        @Test
        public void expandParallel() throws IOException {
            File parentDir = new File(tempDir, "f");
            FileUtils.writeStringToFile(new File(parentDir, "some.txt"), "sdfsdf");
            File childDir = new File(parentDir, "child");
            FileUtils.writeStringToFile(new File(childDir, "child.txt"), "sdfsdf");
            File childDir2 = new File(childDir, "child2");
            FileUtils.writeStringToFile(new File(childDir2, "child.txt"), "sdfsdf");

            List<Product> expand = ProductUtils.expandParallel(parentDir.getAbsolutePath());
            assertThat(expand).size().isEqualTo(3);
        }
    }

    @Nested
    class Filter {
        @Test
        public void test() {
//            SelectorUtils.matchPath()
        }
    }
}
