package com.github.kostyasha.yabuild.idea;

import com.intellij.openapi.diagnostic.Logger;
import com.intellij.openapi.progress.ProgressManager;
import com.intellij.util.EnvironmentUtil;
import com.intellij.util.io.HttpRequests;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

record YabuildScriptDistribution(List<File> classes, List<File> sources, Path docs) {
    private static final Logger LOG = Logger.getInstance(YabuildScriptDistribution.class);
    private static final String WRAPPER_PROPERTIES = "yabuild/wrapper/yabuild-wrapper.properties";
    private static final List<String> MODULES = List.of("core", "extensions", "groovy-dsl", "kotlin-dsl", "test-runner");
    private static final List<String> LANGUAGES = List.of("java", "kotlin");
    private static final Pattern GITHUB_RELEASE =
            Pattern.compile("/([\\w.-]+/[\\w.-]+)/releases/download/(v[0-9][\\w.-]*)/[^/]+");

    static YabuildScriptDistribution resolve(Path root, List<String> reportedClasspath, boolean download) {
        var reported = reportedClasspath.stream().map(File::new).filter(File::isAbsolute).distinct().toList();
        if (root != null && Files.isRegularFile(root.resolve(BuildProcess.WRAPPER_NAME))) {
            try {
                var config = new Properties();
                try (var input = Files.newInputStream(root.resolve(WRAPPER_PROPERTIES))) {
                    config.load(input);
                }
                return fromWrapper(root, config, reported, download);
            } catch (IOException | IllegalArgumentException e) {
                LOG.info("Cannot read YABuild wrapper distribution at " + root, e);
            }
        }
        var classes = reported.isEmpty() ? withExtras(root, List.of(BuildProcess.bundledCli().toFile())) : reported;
        return new YabuildScriptDistribution(classes, List.of(), null);
    }

    private static YabuildScriptDistribution fromWrapper(Path root, Properties config, List<File> reported, boolean download)
            throws IOException {
        var localSetting = config.getProperty("localDistribution");
        if (localSetting != null && !"1".equals(EnvironmentUtil.getEnvironmentMap().get("YABUILD_BOOTSTRAP"))) {
            var relative = Path.of(localSetting).normalize();
            var local = root.resolve(relative);
            if (!relative.isAbsolute() && !relative.startsWith("..") && Files.isRegularFile(local)) {
                return fromCheckout(local, reported, root);
            }
        }
        var uri = archiveUri(config.getProperty("distributionUrl", ""));
        var sha = config.getProperty("distributionSha256", "");
        if (!sha.matches("[0-9a-f]{64}")) throw new IOException("Invalid distribution SHA-256");
        var cache = Path.of(System.getProperty("user.home"), ".yabuild", "cache", "wrapper", sha);
        var installed = installedClasspath(cache, uri.getPath().toLowerCase(Locale.ROOT).endsWith(".zip"));
        var classes = reported.isEmpty() ? withExtras(root, installed) : reported;
        if (classes.isEmpty()) classes = withExtras(root, List.of(BuildProcess.bundledCli().toFile()));

        if ("file".equals(uri.getScheme())) {
            var archive = Path.of(uri);
            var local = fromCheckout(archive, classes, root);
            if (!local.sources().isEmpty()) return local;
        }

        var name = uri.getPath().substring(uri.getPath().lastIndexOf('/') + 1)
                .replaceFirst("(?:-bin)?\\.(?:zip|jar)$", "");
        var sourcesUri = attachmentUri(config, "distributionSourcesUrl", uri.resolve(name + "-sources.zip"));
        var docsUri = attachmentUri(config, "distributionDocsUrl", uri.resolve("yabuild-docs.zip"));
        var sourcesArchive = cache.resolve("yabuild-sources.jar");
        var sources = attachment(sourcesArchive, sourcesUri, download, false);
        if (sources == null && !config.containsKey("distributionSourcesUrl")) {
            var match = GITHUB_RELEASE.matcher(uri.getPath());
            if ("github.com".equalsIgnoreCase(uri.getHost()) && match.matches()) {
                var tagZip = URI.create("https://codeload.github.com/" + match.group(1) + "/zip/refs/tags/" + match.group(2));
                sources = attachment(sourcesArchive, tagZip, download, true);
            }
        }
        var docs = attachment(cache.resolve("yabuild-docs.zip"), docsUri, download, false);
        return new YabuildScriptDistribution(classes, sources == null ? List.of() : List.of(sources.toFile()), docs);
    }

    private static YabuildScriptDistribution fromCheckout(Path artifact, List<File> reported, Path root) {
        var classes = reported.isEmpty() ? withExtras(root, List.of(artifact.toFile())) : reported;
        for (Path checkout = artifact.getParent(); checkout != null; checkout = checkout.getParent()) {
            if (!Files.isRegularFile(checkout.resolve("yabuild_project.kts"))) continue;
            var sources = new ArrayList<File>();
            for (var module : MODULES) {
                for (var language : LANGUAGES) {
                    var directory = checkout.resolve(module).resolve("src/main").resolve(language);
                    if (Files.isDirectory(directory)) sources.add(directory.toFile());
                }
            }
            if (!sources.isEmpty()) {
                var readme = checkout.resolve("README.md");
                return new YabuildScriptDistribution(classes, List.copyOf(sources), Files.isRegularFile(readme) ? readme : null);
            }
        }
        return new YabuildScriptDistribution(classes, List.of(), null);
    }

    private static List<File> installedClasspath(Path cache, boolean zip) throws IOException {
        if (!zip) {
            var jar = cache.resolve("yabuild.jar");
            return Files.isRegularFile(jar) ? List.of(jar.toFile()) : List.of();
        }
        var lib = cache.resolve("yabuild/lib");
        if (!Files.isRegularFile(lib.resolve("core.jar"))) return List.of();
        try (var files = Files.list(lib)) {
            return files.filter(Files::isRegularFile).filter(path -> path.toString().endsWith(".jar"))
                    .sorted().map(Path::toFile).toList();
        }
    }

    private static List<File> withExtras(Path root, List<File> binaries) {
        if (root == null || binaries.isEmpty()) return binaries;
        String extra = EnvironmentUtil.getEnvironmentMap().get("YABUILD_CLASSPATH");
        if (extra == null || extra.isBlank()) return binaries;
        var classes = new ArrayList<>(binaries);
        for (var entry : extra.split(Pattern.quote(File.pathSeparator))) {
            if (!entry.isBlank()) classes.add(root.resolve(entry).normalize().toFile());
        }
        return classes.stream().distinct().toList();
    }

    private static URI attachmentUri(Properties config, String key, URI fallback) {
        var url = config.getProperty(key);
        return url == null ? fallback : archiveUri(url);
    }

    private static URI archiveUri(String url) {
        var uri = URI.create(url);
        if (uri.getUserInfo() != null || uri.getFragment() != null || uri.getPath() == null
                || !("file".equals(uri.getScheme()) || "https".equals(uri.getScheme()) && uri.getHost() != null)) {
            throw new IllegalArgumentException("Expected an HTTPS or local file archive URI");
        }
        return uri;
    }

    private static Path attachment(Path cached, URI uri, boolean download, boolean tagArchive) {
        if (Files.isRegularFile(cached)) return cached;
        if (!download) return null;
        if ("file".equals(uri.getScheme()) && !Files.isRegularFile(Path.of(uri))) return null;
        try {
            Files.createDirectories(cached.getParent());
            var temporary = Files.createTempFile(cached.getParent(), "attachment-", ".tmp");
            try {
                if ("file".equals(uri.getScheme())) {
                    Files.copy(Path.of(uri), temporary, StandardCopyOption.REPLACE_EXISTING);
                } else {
                    HttpRequests.request(uri.toASCIIString()).forceHttps(true).connectTimeout(5000).readTimeout(15000)
                            .saveToFile(temporary, ProgressManager.getInstance().getProgressIndicator());
                }
                try (var archive = new ZipFile(temporary.toFile())) {
                    if (tagArchive) {
                        var normalized = Files.createTempFile(cached.getParent(), "sources-", ".tmp");
                        try {
                            normalizeSources(archive, normalized);
                            Files.move(normalized, cached, StandardCopyOption.REPLACE_EXISTING);
                        } finally {
                            Files.deleteIfExists(normalized);
                        }
                        return cached;
                    }
                    if (archive.size() == 0) throw new IOException("Empty archive");
                }
                Files.move(temporary, cached, StandardCopyOption.REPLACE_EXISTING);
                return cached;
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            LOG.info("Cannot load YABuild attachment " + uri, e);
            return null;
        }
    }

    private static void normalizeSources(ZipFile archive, Path target) throws IOException {
        var entries = new HashSet<String>();
        try (var output = new ZipOutputStream(Files.newOutputStream(target))) {
            var all = archive.entries();
            while (all.hasMoreElements()) {
                ProgressManager.checkCanceled();
                var entry = all.nextElement();
                if (entry.isDirectory()) continue;
                var parts = entry.getName().split("/", 6);
                if (parts.length != 6 || !MODULES.contains(parts[1]) || !parts[2].equals("src")
                        || !parts[3].equals("main") || !LANGUAGES.contains(parts[4])) continue;
                var name = parts[5];
                if (!name.matches("com/github/kostyasha/yabuild/[\\w/.$-]+\\.(?:kt|java)") || !entries.add(name)) continue;
                output.putNextEntry(new ZipEntry(name));
                try (var input = archive.getInputStream(entry)) {
                    input.transferTo(output);
                }
                output.closeEntry();
            }
        }
        if (entries.isEmpty()) throw new IOException("No YABuild sources in tag archive");
    }
}
