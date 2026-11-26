package com.github.kostyasha.yabuild.build;

import com.github.kostyasha.yabuild.api.AbstractTask;
import com.github.kostyasha.yabuild.api.Input;
import com.github.kostyasha.yabuild.api.Project;
import com.github.kostyasha.yabuild.api.TaskInstance;
import com.github.kostyasha.yabuild.api.TaskVersionStrategy;
import com.github.kostyasha.yabuild.api.module.Module;
import com.github.kostyasha.yabuild.dsl.GroovyScripts;
import com.github.kostyasha.yabuild.dsl.Task;
import com.github.kostyasha.yabuild.dsl.TaskSpec;
import groovy.lang.Closure;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.lang3.reflect.FieldUtils;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.JarURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.jar.JarFile;

/** Task implementation bytecode and its symbolic class references, scoped to a loaded project. */
public class ImplementationClasses implements TaskVersionStrategy {
    private record Fingerprint(String checksum, Set<String> references) {}

    private final Map<Class<?>, Map<String, String>> closures = new HashMap<>();
    private final Map<ClassLoader, Map<String, Optional<Fingerprint>>> resolved = new HashMap<>();
    private final Map<String, Fingerprint> resources = new HashMap<>();

    /** Override to reuse the class traversal and choose a different digest. */
    protected String checksum(byte[] bytecode) {
        return DigestUtils.sha256Hex(bytecode);
    }

    @Override
    public String inputLabel() {
        return "Implementation class";
    }

    @Override
    public Map<String, String> snapshot(AbstractTask task) throws IOException {
        GroovyScripts scripts = task.getModule().getProject().getGroovyScripts();
        Map<String, String> implementation = closure(task.getClass(), scripts);
        Map<String, String> result = null;
        for (Field field : FieldUtils.getFieldsListWithAnnotation(task.getClass(), Input.class)) {
            Object value;
            try {
                value = FieldUtils.readField(field, task, true);
            } catch (IllegalAccessException e) {
                throw new IOException("Cannot inspect task input " + field.getName(), e);
            }
            if (value instanceof Closure<?> action) {
                if (result == null) result = new TreeMap<>(implementation);
                for (var entry : closure(action.getClass(), scripts).entrySet()) {
                    result.put(field.getName() + " -> " + entry.getKey(), entry.getValue());
                }
            }
        }
        return result == null ? implementation : result;
    }

    private synchronized Map<String, String> closure(Class<?> root, GroovyScripts scripts) throws IOException {
        Map<String, String> cached = closures.get(root);
        if (cached != null) return cached;

        Map<String, String> result = new TreeMap<>();
        ArrayDeque<String> pending = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        pending.add(root.getName());
        try (ClassFiles files = new ClassFiles()) {
            while (!pending.isEmpty()) {
                String name = pending.removeFirst();
                if (!visited.add(name)) continue;
                Fingerprint entry = lookup(root.getClassLoader(), name, files, scripts);
                if (entry == null) {
                    if (name.equals(root.getName())) {
                        throw new IOException("Cannot read implementation bytecode for " + name);
                    }
                    continue; // Platform classes and optional types absent from this loader.
                }
                result.put(name, entry.checksum());
                pending.addAll(entry.references());
            }
        }
        cached = Map.copyOf(result);
        closures.put(root, cached);
        return cached;
    }

    // These types bridge ordinary task code to the entire build engine or Groovy compiler.
    // Keep their own fingerprints, but stop the implementation traversal at this boundary.
    private static boolean runtimeBoundary(String name) {
        return name.equals(AbstractTask.class.getName()) || name.equals(Project.class.getName())
                || name.equals(Module.class.getName()) || name.equals(TaskInstance.class.getName())
                || name.equals(Task.class.getName()) || name.equals(TaskSpec.class.getName())
                || name.equals(ImplementationClasses.class.getName())
                || name.startsWith("groovy.") || name.startsWith("org.codehaus.groovy.")
                || name.startsWith("org.apache.groovy.");
    }

    private Fingerprint lookup(ClassLoader loader, String name, ClassFiles files, GroovyScripts scripts) throws IOException {
        var index = resolved.computeIfAbsent(loader, unused -> new HashMap<>());
        var known = index.get(name);
        if (known != null) return known.orElse(null);

        Fingerprint entry = null;
        for (ClassLoader current = loader; current != null; current = current.getParent()) {
            byte[] compiled = scripts.classBytes(current, name);
            if (compiled != null) {
                var ownerIndex = resolved.computeIfAbsent(current, unused -> new HashMap<>());
                entry = ownerIndex.computeIfAbsent(name, unused -> Optional.of(inspect(compiled, true))).orElseThrow();
                break;
            }
        }
        if (entry == null) {
            URL url = loader.getResource(name.replace('.', '/') + ".class");
            if (url != null && !url.getProtocol().equals("jrt")) {
                String key = url.toExternalForm();
                entry = resources.get(key);
                if (entry == null) {
                    byte[] bytes = files.read(url);
                    entry = runtimeBoundary(name)
                            ? new Fingerprint(checksum(bytes), Set.of())
                            : inspect(bytes, false);
                    resources.put(key, entry);
                }
            }
        }
        index.put(name, Optional.ofNullable(entry));
        return entry;
    }

    // Reuse each archive for this traversal, without the JVM-wide JarURLConnection cache.
    // A later project with a fresh loader can replace a plugin JAR at the same path.
    private static final class ClassFiles implements AutoCloseable {
        private final Map<String, JarFile> archives = new HashMap<>();

        byte[] read(URL url) throws IOException {
            var connection = url.openConnection();
            connection.setUseCaches(false);
            if (connection instanceof JarURLConnection jar && jar.getJarFileURL().getProtocol().equals("file")) {
                String location = jar.getJarFileURL().toExternalForm();
                JarFile archive = archives.get(location);
                if (archive == null) {
                    archive = new JarFile(Path.of(URI.create(location)).toFile(), false);
                    archives.put(location, archive);
                }
                try (InputStream in = archive.getInputStream(archive.getJarEntry(jar.getEntryName()))) {
                    return in.readAllBytes();
                }
            }
            try (InputStream in = connection.getInputStream()) {
                return in.readAllBytes();
            }
        }

        @Override
        public void close() throws IOException {
            for (JarFile archive : archives.values()) archive.close();
        }
    }

    // External .class files are hashed verbatim. For in-memory DSL classes, discard debug
    // locations so moving an unrelated task's declaration in the script doesn't invalidate it.
    private Fingerprint inspect(byte[] bytecode, boolean fromScript) {
        Set<String> references = new HashSet<>();
        ClassWriter target = new ClassWriter(0);
        Remapper collector = new Remapper() {
            @Override
            public String map(String internalName) {
                references.add(internalName.replace('/', '.'));
                return internalName;
            }
        };
        ClassRemapper visitor = new ClassRemapper(target, collector) {
            // Nest membership is bookkeeping, not a reference from this class to each sibling.
            @Override
            public void visitInnerClass(String name, String outer, String inner, int access) {
                target.visitInnerClass(name, outer, inner, access);
            }

            @Override
            public void visitNestHost(String host) {
                target.visitNestHost(host);
            }

            @Override
            public void visitNestMember(String member) {
                target.visitNestMember(member);
            }

            @Override
            public void visitOuterClass(String owner, String name, String descriptor) {
                target.visitOuterClass(owner, name, descriptor);
            }
        };
        new ClassReader(bytecode).accept(visitor, ClassReader.SKIP_DEBUG);
        return new Fingerprint(checksum(fromScript ? target.toByteArray() : bytecode), references);
    }
}
