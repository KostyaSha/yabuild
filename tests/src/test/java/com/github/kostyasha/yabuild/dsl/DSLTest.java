package com.github.kostyasha.yabuild.dsl;

import groovy.lang.Binding;
import groovy.lang.GroovyShell;
import groovy.util.DelegatingScript;
import org.codehaus.groovy.ast.ClassNode;
import org.codehaus.groovy.classgen.GeneratorContext;
import org.codehaus.groovy.control.CompilationFailedException;
import org.codehaus.groovy.control.CompilePhase;
import org.codehaus.groovy.control.CompilerConfiguration;
import org.codehaus.groovy.control.SourceUnit;
import org.codehaus.groovy.control.customizers.CompilationCustomizer;
import org.codehaus.groovy.control.customizers.ImportCustomizer;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;
import org.junit.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * Attempt to forbid calling private methods from DSL. (Doesn't work)
 */
public class DSLTest {

    private static final Logger log = LoggerFactory.getLogger(DSLTest.class);

    @Test
    public void dsl() throws IOException {

        Map<String, Integer> lineNumbers = new HashMap<>();
        final CompilerConfiguration cc = new CompilerConfiguration();
        cc.setScriptBaseClass(DelegatingScript.class.getName());
        cc.setTargetDirectory("target/groovy");
        cc.setParameters(true);

        final ImportCustomizer importCustomizer = new ImportCustomizer();
//        importCustomizer.addImports(ScriptedTask.class.getName());
        cc.addCompilationCustomizers(importCustomizer);

        final SecureASTCustomizer secureASTCustomizer = new SecureASTCustomizer();
        secureASTCustomizer.setMethodDefinitionAllowed(false);

        secureASTCustomizer.addExpressionCheckers(new DSLAllowedExpressionChecker());
        secureASTCustomizer.addExpressionCheckers(new TasksLineNumberRemember(lineNumbers));
        cc.addCompilationCustomizers(secureASTCustomizer);


//        cc.addCompilationCustomizers(new MyCompilationCustomizer());
//cc.addCompilationCustomizers(new ASTTransformationCustomizer());

//        cc.addCompilationCustomizers(new CompilationCustomizer(CompilePhase.CONVERSION) {
//            @Override
//            public void call(SourceUnit source, GeneratorContext context, ClassNode classNode)
//                    throws CompilationFailedException {
////                classNode.addAnnotation(new AnnotationNode(new ClassNode(CompileStatic.class)));
//            }
//        });



        final Binding binding = new Binding();

//        binding.setVariable("tasks", new Tasks(new InnerClass()));

        GroovyShell sh = new GroovyShell(Thread.currentThread().getContextClassLoader(), binding, cc);
        DelegatingScript script = (DelegatingScript) sh.parse(new File("src/test/resources/dsl/some.groovy"));

        final SomeSpec someSpec = new SomeSpec();
        script.setDelegate(someSpec);
        script.run();

    }

    private static class MyCompilationCustomizer extends CompilationCustomizer {
        public MyCompilationCustomizer() {
            super(CompilePhase.CONVERSION);
        }

        @Override
        public void call(SourceUnit source, GeneratorContext context, ClassNode classNode)
                throws CompilationFailedException {
            log.debug("test");
        }
    }
}
