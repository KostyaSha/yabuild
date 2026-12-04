package com.github.kostyasha.yabuild.idea;

import com.intellij.ide.highlighter.JavaFileType;
import com.intellij.openapi.project.DumbService;
import com.intellij.psi.JavaPsiFacade;
import com.intellij.psi.PsiClass;
import com.intellij.psi.PsiElement;
import com.intellij.psi.PsiFile;
import com.intellij.psi.PsiFileFactory;
import com.intellij.psi.PsiJavaFile;
import com.intellij.psi.search.GlobalSearchScope;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

final class YabuildEditorSymbols {
    private static final String SOURCES = "/yabuild-task-sources/";
    private static final String TASK_REGISTRY = SOURCES + "META-INF/yabuild/com.github.kostyasha.yabuild.api.AbstractTask";
    private static final String INPUT = "com.github.kostyasha.yabuild.api.Input";
    private static final Map<String, String> BUILT_INS = loadTaskNames();
    static final Map<String, String> DSL = Map.ofEntries(
            Map.entry("tasks", "Defines the tasks registered by this module."),
            Map.entry("module", "Configures the current YABuild module."),
            Map.entry("include", "Loads another configuration script into this module."),
            Map.entry("includeModule", "Adds the module at a path relative to the project root."),
            Map.entry("includeProject", "Includes another project under a named task path."),
            Map.entry("sourceScopes", "Declares named Java, Kotlin and resource directories for this module."),
            Map.entry("main", "Declares the module's production source directories."),
            Map.entry("test", "Declares the module's test source directories."),
            Map.entry("scope", "Declares an additional source scope with production or test roots."),
            Map.entry("java", "Adds Java source directories to the current scope."),
            Map.entry("kotlin", "Adds Kotlin source directories to the current scope."),
            Map.entry("resources", "Adds resource directories to the current scope."),
            Map.entry("fromScope", "Uses the source and resource directories from a named scope."),
            Map.entry("register", "Registers a named task implementation."),
            Map.entry("registerFromJar", "Registers a task whose implementation is produced by another task."),
            Map.entry("registerScripted", "Registers a task that runs a script action."),
            Map.entry("depends", "Adds task dependencies. Use a local name or a path such as //module:task."),
            Map.entry("task", "Looks up a task registered in the module."),
            Map.entry("jvmJar", "Compiles Java or Kotlin sources and packs the classes and resources into a JAR."),
            Map.entry("jar", "Packages classes and resources and can create a matching source JAR."),
            Map.entry("fatJar", "Merges task products and other JAR archives into one JAR."),
            Map.entry("description", "Sets the description displayed for a module or task."),
            Map.entry("group", "Groups tasks in the task list."),
            Map.entry("isolation", "Sets the class-loading policy for tasks."));
    private static final Map<String, String> JAR_INPUT_DOCS = Map.ofEntries(
            Map.entry("source", "One source file or directory, relative to the module."),
            Map.entry("sources", "The complete list of source files or directories, relative to the module."),
            Map.entry("resources", "Directories copied to the root of the JAR."),
            Map.entry("jarName", "The output JAR filename."),
            Map.entry("manifestClasspath", "Runtime JAR paths relative to the generated JAR for its manifest."),
            Map.entry("moduleJars", "JAR products from other tasks. Declare those tasks in depends as well."),
            Map.entry("classpath", "Additional compile classpath entries."),
            Map.entry("classpathFile", "A file with entries separated by the platform path separator."),
            Map.entry("kotlinCompilerClasspath", "The classpath that contains the Kotlin compiler."),
            Map.entry("kotlinCompilerClasspathFile", "A file containing the Kotlin compiler classpath."),
            Map.entry("release", "The target Java release as a string. Defaults to 17."),
            Map.entry("javaHome", "The JDK used for compilation."),
            Map.entry("javaOptions", "Extra javac arguments."),
            Map.entry("kotlinOptions", "Extra Kotlin compiler arguments."),
            Map.entry("mainClass", "The executable JAR's main class."),
            Map.entry("archives", "Additional JAR files to merge."),
            Map.entry("manifestAttributes", "Additional attributes written to the JAR manifest."));
    private static final List<String> JVM_INPUTS = List.of("fromScope", "source", "sources", "resources", "jarName", "moduleJars",
            "classpath", "classpathFile", "kotlinCompilerClasspath", "kotlinCompilerClasspathFile", "release",
            "javaHome", "javaOptions", "kotlinOptions", "manifestClasspath");
    private static final List<String> FAT_INPUTS = List.of("jarName", "mainClass", "moduleJars", "archives",
            "manifestAttributes", "classpathFile");

    private YabuildEditorSymbols() {}

    static Map<String, String> taskClasses() { return BUILT_INS; }

    static String documentation(String name, YabuildScript.Call owner) {
        if (owner != null) {
            String text = switch (owner.name()) {
                case "jvmJar" -> JVM_INPUTS.contains(name) ? JAR_INPUT_DOCS.get(name) : null;
                case "fatJar" -> FAT_INPUTS.contains(name) ? JAR_INPUT_DOCS.get(name) : null;
                default -> null;
            };
            if (text != null) return text;
        }
        return DSL.get(name);
    }

    static Set<String> inputs(PsiFile file, YabuildScript script, YabuildScript.Call owner) {
        var names = new LinkedHashSet<String>();
        if (owner.name().equals("jvmJar")) names.addAll(JVM_INPUTS);
        else if (owner.name().equals("fatJar")) names.addAll(FAT_INPUTS);
        else if (owner.name().equals("jar")) names.addAll(List.of("fromScope", "name", "classes"));
        else {
            PsiClass taskClass = findClass(file, script, owner.className(), true);
            if (taskClass != null) {
                for (var field : taskClass.getAllFields()) {
                    if (field.hasAnnotation(INPUT)) names.add(field.getName());
                }
            }
        }
        return names;
    }

    static PsiClass findClass(PsiFile file, YabuildScript script, String name, boolean bundledSource) {
        if (name == null || name.isBlank() || DumbService.isDumb(file.getProject())) return null;
        String qualified = name.contains(".") ? name : script.importedName(name);
        if (qualified == null) qualified = BUILT_INS.get(name);
        if (qualified == null) return null;

        var project = file.getProject();
        PsiClass task = JavaPsiFacade.getInstance(project).findClass(qualified, GlobalSearchScope.allScope(project));
        if (task != null || !bundledSource || !BUILT_INS.containsValue(qualified)) return task;
        try (var source = YabuildEditorSymbols.class.getResourceAsStream(SOURCES + qualified.replace('.', '/') + ".java")) {
            if (source == null) return null;
            var psi = PsiFileFactory.getInstance(project).createFileFromText(
                    qualified.substring(qualified.lastIndexOf('.') + 1) + ".java",
                    JavaFileType.INSTANCE, new String(source.readAllBytes(), StandardCharsets.UTF_8));
            if (psi instanceof PsiJavaFile javaFile && javaFile.getClasses().length > 0) {
                return javaFile.getClasses()[0];
            }
            return null;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static PsiElement taskReference(PsiFile file, YabuildScript script, String reference) {
        String module = module(file);
        String absolute = qualifiedTask(module, TaskGutterProvider.projectRoot(file.getProject(), module), reference);
        if (absolute == null) return null;
        if (absolute.startsWith(module + ":")) {
            String name = absolute.substring(absolute.lastIndexOf(':') + 1);
            for (var declaration : script.declarations()) {
                if (declaration.name().equals(name)) return file.findElementAt(declaration.token().start());
            }
        }
        var declaration = TaskGutterProvider.declaration(file.getProject(), absolute);
        return declaration == null ? null : declaration.element(file.getProject());
    }

    static Set<String> taskReferences(PsiFile file, YabuildScript script) {
        var names = new LinkedHashSet<String>();
        String module = module(file);
        String localPrefix = module + ":";
        String projectRoot = TaskGutterProvider.projectRoot(file.getProject(), module);
        for (var declaration : script.declarations()) names.add(declaration.name());
        for (String name : TaskGutterProvider.paths(file.getProject())) {
            if (name.startsWith(localPrefix)) names.add(name.substring(localPrefix.length()));
            if (projectRoot.equals("//")) names.add(name);
            else if (name.startsWith(projectRoot + ":")) names.add("//" + name.substring(projectRoot.length()));
            else if (name.startsWith(projectRoot + "/")) names.add("//" + name.substring(projectRoot.length() + 1));
        }
        return names;
    }

    private static String module(PsiFile file) {
        var virtualFile = file.getOriginalFile().getVirtualFile();
        if (virtualFile == null || !virtualFile.isInLocalFileSystem()) return "//";
        var project = file.getProject();
        String owner = TaskGutterProvider.declarationModule(project, virtualFile);
        if (owner != null) return owner;
        Path root = TaskGutterProvider.root(project);
        if (root == null && project.getBasePath() != null) root = Path.of(project.getBasePath());
        if (root == null) return "//";
        var directory = virtualFile.getParent();
        while (directory != null) {
            Path candidate = Path.of(directory.getPath());
            if (!candidate.startsWith(root)) break;
            if (directory.findChild("yabuild_module.kts") != null || directory.findChild("yabuild_module.groovy") != null) {
                return "//" + root.relativize(candidate).toString().replace(java.io.File.separatorChar, '/');
            }
            directory = directory.getParent();
        }
        return "//";
    }

    private static String qualifiedTask(String module, String projectRoot, String reference) {
        if (reference.isBlank() || !reference.matches("[\\w./:-]+")) return null;
        if (reference.startsWith("//")) {
            if (projectRoot.equals("//")) return reference;
            return projectRoot + (reference.startsWith("//:") ? "" : "/") + reference.substring(2);
        }
        int colon = reference.indexOf(':');
        if (colon < 0) return module + ":" + reference;
        String path = Path.of("/" + module.substring(2)).resolve(reference.substring(0, colon)).normalize().toString();
        return "//" + path.substring(1).replace(java.io.File.separatorChar, '/') + reference.substring(colon);
    }

    private static Map<String, String> loadTaskNames() {
        var types = new LinkedHashMap<String, String>();
        try (var stream = YabuildEditorSymbols.class.getResourceAsStream(TASK_REGISTRY)) {
            if (stream == null) return Map.of();
            var reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
            reader.lines().map(String::strip).filter(type -> type.endsWith("Task") && !type.startsWith("#"))
                    .sorted().forEach(type -> types.put(type.substring(type.lastIndexOf('.') + 1), type));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return java.util.Collections.unmodifiableMap(types);
    }
}
