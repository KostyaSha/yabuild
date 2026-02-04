package com.github.kostyasha.yabuild.utils;

//import io.github.classgraph.ClassGraph;
//import io.github.classgraph.ClassInfo;
//import io.github.classgraph.ClassInfoList;
//import io.github.classgraph.ScanResult;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public class ClassUtils {

//    public static Set<Class<?>> findClasses(Annotation annotation) {
//        try (ScanResult result = new ClassGraph()
//                .enableClassInfo()
//                .enableAnnotationInfo()
//                .scan()) {
//
//            ClassInfoList classInfos = result.getClassesWithAnnotation(annotation.getClass().getName());
//            return classInfos.stream()
//                    .map(ClassInfo::loadClass)
//                    .collect(Collectors.toSet());
//        }
//    }
//
//
//    public static <T> List<Class<T>> findImplementingClasses(Class<T> parent) {
//        try (ScanResult result = new ClassGraph()
//                .enableClassInfo()
//                .enableAnnotationInfo()
//                .scan()) {
//
//            ClassInfoList classInfos = result.getClassesImplementing(parent);
//            return classInfos.stream()
//                    .map(classInfo -> (Class<T>) classInfo.loadClass())
//                    .collect(Collectors.toList());
//        }
//    }

//    public static <T> List<Class<T>> findExtendingClasses(Class<T> parent) {
//        try (ScanResult result = new ClassGraph()
//                .enableClassInfo()
//                .enableAnnotationInfo()
//                .scan()) {
//
//            ClassInfoList classInfos = result.getSubclasses(parent);
//            return classInfos.stream()
//                    .map(classInfo -> (Class<T>) classInfo.loadClass())
//                    .collect(Collectors.toList());
//        }
//    }



//    public <T> Set<Class<T>> findClasses(Annotation annotation, Class<T> target) {
//
//    }


//    public static Class<MBuildJavaJob> findJob(String name) throws IOException
//    {
//        final Set<Class> classes = findAllClassesUsingClassLoader("com.github.kostyasha.yabuild.jobs");
//        for (Class clazz : classes)
//        {
//            MBuildJob classAnnotation = (MBuildJob) clazz.getAnnotation(MBuildJob.class);
//            if (classAnnotation.name().equals(name))
//            {
//                return clazz;
//            }
//        }
//        return null;
//    }

//    public static Set<Class> findAllClassesUsingClassLoader(ClassLoader classLoader,
//                                                            String packageName) throws IOException
//    {
//        try (InputStream stream = classLoader
//                .getResourceAsStream(packageName.replaceAll("[.]", "/"));
//             BufferedReader reader = new BufferedReader(new InputStreamReader(stream)))
//        {
//            return reader.lines()
//                    .filter(line -> line.endsWith(".class"))
//                    .map(line -> getClass(line, packageName))
//                    .collect(Collectors.toSet());
//        }
//    }
//
//    private static Class getClass(String className, String packageName)
//    {
//        try {
//            return Class.forName(packageName + "." + className.substring(0, className.lastIndexOf('.')));
//        } catch (ClassNotFoundException e) {
//            return null;
//        }
//    }
//
//    public static Class findClass(String name,
//                                  Class<? extends Annotation> annotation,
//                                  String packageName) {
//        ClassPathScanningCandidateComponentProvider provider = new ClassPathScanningCandidateComponentProvider(false);
//        provider.addIncludeFilter(new AnnotationTypeFilter(annotation));
//
//        List<String> annotatedBeans = new ArrayList<>();
//        Set<BeanDefinition> beanDefs = provider.findCandidateComponents(packageName);
//
//        for (BeanDefinition bd : beanDefs) {
//            if (bd instanceof AnnotatedBeanDefinition) {
//                final AnnotatedBeanDefinition annotatedBeanDefinition = (AnnotatedBeanDefinition) bd;
//                Map<String, Object> annotAttributeMap = annotatedBeanDefinition
//                        .getMetadata()
//                        .getAnnotationAttributes(annotation.getCanonicalName());
//                final Object name1 = annotAttributeMap.get("name");
//                annotatedBeans.add(name1.toString());
//                if (name.equals(name1.toString()))
//                {
//                    final String className = annotatedBeanDefinition.getMetadata().getClassName();
//                    try
//                    {
//                        return ClassLoader.getSystemClassLoader().loadClass(className);
//                    } catch (ClassNotFoundException e)
//                    {
//                        throw new RuntimeException(e);
//                    }
//                }
//            }
//        }
//
//        return null;
//    }
}
