package com.github.kostyasha.yabuild.utils;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskParent;
import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.api.io.ProductsProvider;
import com.github.kostyasha.yabuild.api.io.filter.IncludeDir;
import com.github.kostyasha.yabuild.exceptions.YABuildException;
import org.apache.commons.io.FileUtils;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static com.github.kostyasha.yabuild.api.io.Product.newProduct;
import static org.apache.tools.ant.types.selectors.SelectorUtils.matchPath;

public final class ProductUtils {
    private ProductUtils() {
    }

    public static ChangeStatus compareProducts(List<Product> newProductss, List<Product> oldProductss) {
        if (oldProductss == null) {
            return ChangeStatus.NEW;
        }

        HashMap<String, HashSet<Product>> added = new HashMap<>();
        HashMap<String, HashSet<Product>> removed = new HashMap<>();
        HashMap<String, HashSet<Product>> same = new HashMap<>();
        HashMap<String, HashSet<Product>> changed = new HashMap<>();

        HashMap<String, HashSet<Product>> newMap = new HashMap<>();
        for (Product pr : newProductss) {
            newMap.computeIfAbsent(pr.getDst(), k -> new HashSet<>());
            newMap.get(pr.getDst()).add(pr);
        }

        HashMap<String, HashSet<Product>> oldMap = new HashMap<>();
        for (Product pr : oldProductss) {
            oldMap.computeIfAbsent(pr.getDst(), k -> new HashSet<>());
            oldMap.get(pr.getDst()).add(pr);
        }

        for (Map.Entry<String, HashSet<Product>> entry : newMap.entrySet()) {
            final String dst = entry.getKey();
            final HashSet<Product> newProducts = entry.getValue();
            final HashSet<Product> oldProducts = oldMap.get(dst);
            // first ensure that we have no meta collisions
            verifyMetaCollision(newProducts);

            if (oldProducts == null) {
                added.computeIfAbsent(dst, k -> new HashSet<>());
                added.get(dst).addAll(newProducts);
            } else {
                // TODO decide what to do with multiple products
                verifyMetaCollision(oldProducts);

                final Product newProduct = newProducts.iterator().next();
                final Product oldProduct = oldProducts.iterator().next();
                if (newProduct.isChanged(oldProduct)) {
                    changed.computeIfAbsent(dst, k -> new HashSet<>());
                    changed.get(dst).addAll(newProducts);
                } else {
                    same.computeIfAbsent(dst, k -> new HashSet<>());
                    same.get(dst).addAll(newProducts);
                }
            }
        }

        for (Map.Entry<String, HashSet<Product>> entry : oldMap.entrySet()) {
            final String dst = entry.getKey();
            final HashSet<Product> oldProducts = entry.getValue();
            final HashSet<Product> newProducts = newMap.get(dst);
            if (newProducts == null || newProducts.isEmpty()) {
                removed.computeIfAbsent(dst, k -> new HashSet<>());
                removed.get(dst).addAll(oldProducts);
            }
        }

        if (!changed.isEmpty() || !added.isEmpty() || !removed.isEmpty()) {
            return ChangeStatus.CHANGED;
        }

        return ChangeStatus.UPTODATE;
    }

    public static void verifyMetaCollision(Product... products) {
        final HashSet<Product> p = new HashSet<>(List.of(products));
        verifyMetaCollision(p);
    }

    public static void verifyMetaCollision(HashSet<Product> products) {
        final HashSet<Object> metas = new HashSet<>();
        products.forEach(p -> metas.add(p.getMeta()));
        if (metas.size() > 1) {
            throw new IllegalStateException("Meta collision " + metas);
        }
    }

    /**
     * A-la mbuild2 method that normalizes various Product containing objects into List of Products.
     */
    public static List<Product> expand(Object... objects) throws YABuildException {
        final List<Product> out = new ArrayList<>();
        Arrays.stream(objects)
                .forEach(obj -> {
                    if (obj == null) {
                        // do nothing
                    } else if (obj instanceof Product pr) {
                        out.add(pr);
                    } else if (obj instanceof Collection<?> lpr) {
                        lpr.stream()
                                .filter(Objects::nonNull)
                                .forEach(lprobj -> {
                                    if (lprobj instanceof Product pr) {
                                        out.add(pr);
                                    } else {
                                        out.addAll(expand(lprobj));
                                    }
                                });
                    } else if (obj instanceof ProductsProvider pp) {
                        out.addAll(pp.get());
                    } else if (obj instanceof TaskInstance ti) {
                        out.addAll(expand(ti.getTask().getOutput()));
                    } else if (obj instanceof String str) {
                        File file = new File(str);
                        if (file.isDirectory()) {
                            try (Stream<Path> paths = Files.walk(file.toPath())) {
                                paths.filter(path -> !path.toFile().isDirectory())
                                        .forEach(path ->
                                                out.add(newProduct(path.toFile(), PathUtils.relativeToParent(file, path.toFile())))
                                        );
                            } catch (IOException io) {
                                throw new YABuildException(io);
                            }
                        } else {
                            out.add(newProduct(file));
                        }
                    } else {
                        throw new YABuildException("Can't expand class " + obj.getClass());
                    }
                });
        return out;
    }

    public static List<Product> expandParallel(Object... objects) throws YABuildException {
//        final List<Product> out = new ArrayList<>();
        final List<Product> out = Collections.synchronizedList(new ArrayList<>());
        Arrays.stream(objects)
                .parallel()
                .forEach(obj -> {
                    if (obj == null) {
                        // do nothing
                    } else if (obj instanceof Product pr) {
                        out.add(pr);
                    } else if (obj instanceof Collection<?> lpr) {
                        lpr.stream()
                                .parallel()
                                .filter(Objects::nonNull)
                                .forEach(lprobj -> {
                                    if (lprobj instanceof Product pr) {
                                        out.add(pr);
                                    } else {
                                        out.addAll(expand(lprobj));
                                    }
                                });
                    } else if (obj instanceof ProductsProvider pp) {
                        out.addAll(pp.get());
                    } else if (obj instanceof TaskInstance ti) {
                        out.addAll(expand(ti.getTask().getOutput()));
                    } else if (obj instanceof String str) {
                        File file = new File(str);
                        if (file.isDirectory()) {
                            try (Stream<Path> paths = Files.walk(file.toPath())) {
                                Set<Product> collect = paths.parallel()
                                        .filter(path -> !path.toFile().isDirectory())
                                        .map(path -> newProduct(path.toFile(), PathUtils.relativeToParent(file, path.toFile())))
                                        .collect(Collectors.toSet());
                                out.addAll(collect);
                            } catch (IOException io) {
                                throw new YABuildException(io);
                            }
                        } else {
                            out.add(newProduct(file));
                        }
                    } else {
                        throw new YABuildException("Can't expand class " + obj.getClass());
                    }
                });
        return out;
    }

    public static List<Product> copySmart(final List<Product> srcProducts, File dstDir,
                                          TaskParent logContext, boolean mdebug) throws YABuildException {
        dstDir.mkdirs();
        final List<Product> dstProducts = expandDir(dstDir);

        // Delete dst which doesn't exist.
        final List<String> dsts = srcProducts.stream().map(Product::getDst).toList();
        for (Product dstp : dstProducts) {
            if (!dsts.contains(dstp.getDst())) {
                final File file = new File(dstDir, dstp.getDst());
                // TODO relativize
                logContext.logln("Removing ", file.getAbsolutePath());
                FileUtils.deleteQuietly(file);
            }
        }
        // Cleanup dirs
        for (File emptyDir : getEmptyDirs(dstDir)) {
            logContext.logln("Removing empty dir: ", emptyDir.getAbsolutePath());
            emptyDir.delete();
        }

        // Copy new files
        final List<Product> outProducts = new ArrayList<>();
        final Map<String, Product> dstsMap = dstProducts.stream()
                .collect(Collectors.toMap(Product::getDst, c -> c));

        for (Product srcp : srcProducts) {
            // creating dst product with meta copy from source
            final Product dstp = newProduct(new File(dstDir, srcp.getDst()), srcp.getDst(), srcp.getMeta());
            dstp.setMTime(srcp.getMTime());
            dstp.setDigest(srcp.getDigest());

            //TODO faster verification
            if (srcp.getDirty()) {
                dstp.setDirty();
            }
            // 1. if there is no dst, then copy
            // 2. check src vs dst for change
            if (!dstsMap.containsKey(dstp.getDst()) || dstp.isChangedRefreshed()) {
                dstp.setDirty();
                if (mdebug && dstsMap.containsKey(srcp.getDst())) {
                    logContext.logln("[MDEBUG] dstp.dst ", rootPath(dstsMap.get(srcp.getDst()).getDst()));
                    logContext.logln("[MDEBUG] dstp.meta ", dstp.getMeta());
                    logContext.logln("[MDEBUG] srcp.dst ", rootPath(srcp.getDst()));
                    logContext.logln("[MDEBUG] src.meta ", srcp.getMeta());
                }

                dstp.getSrcFile().getParentFile().mkdirs();
                if (mdebug) {
                    logContext.logln("Copying ", rootPath(srcp.getSrcFile().getAbsolutePath()),
                            " to ", rootPath(dstp.getSrc()));
                }
                dstp.copySrcFileFrom(srcp);
                // Always update mtime and digest
                // Either it will keep mtime/digest before copy.
                dstp.fingerprint(true);
            }
            outProducts.add(dstp);
        }
        return outProducts;
    }

    /**
     * Todo relativize from module.
     */
    private static String rootPath(String dst) {
        return dst;
    }

    private static List<File> getEmptyDirs(File dstDir) throws YABuildException {
        if (!dstDir.exists()) {
            return Collections.emptyList();
        }
        try (Stream<Path> paths = Files.walk(dstDir.toPath())) {
            return paths.sorted(Comparator.reverseOrder())
                    .map(Path::toFile)
                    .filter(File::isDirectory)
//                    .filter(dir -> !dir.equals(dstDir))
                    .filter(dir -> dir.listFiles().length == 0)
                    .toList();
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }

    public static List<Product> expandDir(File dir) throws YABuildException {
        final ArrayList<Product> out = new ArrayList<>();
        // everything under 'dir'
        final IncludeDir includeDir = new IncludeDir("");
        try {
            includeDir.apply(out, dir);
        } catch (IOException e) {
            throw new YABuildException(e);
        }
        return out;
    }

    public static List<Product> filter(ProductsProvider productsProvider, String filterDstPattern) throws YABuildException {
        return productsProvider.get()
                .stream()
                .filter(pr -> matchPath(filterDstPattern, pr.getDst()))
                .toList();
    }

    public static List<Product> filterGlob(ProductsProvider productsProvider, String glob) throws YABuildException {
        final PathMatcher pathMatcher = FileSystems.getDefault().getPathMatcher("glob:" + glob);
        return productsProvider.get()
                .stream()
                .filter(pr -> pathMatcher.matches(Path.of(pr.getDst())))
                .toList();
    }


    public static void verifyListContainsProducts(List<?> list) {
        for (Object o : list) {
            if (!(o instanceof Product)) {
                throw new RuntimeException("Not a product: " + o.getClass());
            }
        }
    }
}
