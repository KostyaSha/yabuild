package com.github.kostyasha.yabuild.api.io.filter;

import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.utils.PathUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static com.github.kostyasha.yabuild.api.io.Product.newProduct;

public final class IncludeDir implements IncludeFilter {
    private final String dir;
    private String subDir = null;

    /**
     * Directory files from will be included.
     * Product will have relative to this dir dst.
     */
    public IncludeDir(String dir) {
        this.dir = dir;
    }

    /**
     * <pre>
     * {@code
     * Product.expand('res/ui' => "** /*.png")
     *      =
     *      Product[src='res/ui/dialog/button_ok.png', dst='dialog/button_ok.png']
     *  }
     * </pre>
     * <p>
     * ("subDir", "dir")
     * Product[src="subDir/dir/file.png", dst="file.png")
     *
     * @param subDir directory from which include files
     * @param dir    directory under which generate Product dst name.
     */
    public IncludeDir(String subDir, String dir) {
        this.subDir = subDir;
        this.dir = dir;
    }

    @Override
    public void apply(List<Product> products, File baseDir) throws IOException {
        final File rootDir = new File(baseDir, dir);
        try (Stream<Path> paths = Files.walk(rootDir.toPath())) {
            paths.filter(path -> !path.toFile().isDirectory())
                    .forEach(path ->
                            products.add(newProduct(path.toFile(), PathUtils.relativeToParent(rootDir, path.toFile())))
                    );
        }
    }
}
