package com.github.kostyasha.yabuild.dsl;

import groovy.lang.Closure;

import java.util.HashMap;
import java.util.Map;

import static java.lang.System.getProperty;
import static org.codehaus.groovy.runtime.InvokerHelper.getMetaClass;

public abstract class GroovySpec /** extends GroovyObjectSupport **/{
    protected Map<String, Object> otherProperties = new HashMap<>();

    public Map<String, Object> getOtherProperties() {
        return otherProperties;
    }

    public void propertyMissing(String name, Object value) {
        otherProperties.put(name, value);
    }

    /**
     * Allows custom TaskSpec contribute properties.
     */
    public void postBind() {
    }

//    public static <T extends GroovySpec> T bindClosure(Class<T> clazz, Closure<?> cl) {
//        T value;
//        try {
//            value = clazz.getDeclaredConstructor().newInstance();
//        } catch (InstantiationException | IllegalAccessException | InvocationTargetException | NoSuchMethodException e) {
//            throw new RuntimeException(e);
//        }
//
//        cl.setDelegate(value);
//        cl.setResolveStrategy(Closure.DELEGATE_FIRST);
//        cl.call(value);
//
//        return value;
//    }

    public static  <T extends GroovySpec> void bindClosure(T value, Closure<?> cl) {
        cl.setDelegate(value);
        cl.setResolveStrategy(Closure.DELEGATE_FIRST);
        cl.call(value); // set it
        value.postBind();
    }

//    public void methodMissing(String name, Object args) throws NoSuchMethodException,
//            InvocationTargetException, InstantiationException, IllegalAccessException {
//        otherProperties.put(name, args);
////        MetaProperty metaProperty = getMetaClass().getMetaProperty(name);
////        if (metaProperty != null) {
////            Closure closure = (Closure) ((Object[]) args)[0];
////            Object value = getProperty(name) == null ?
////                    metaProperty.getType().getConstructor().newInstance() :
////                    getProperty(name);
////            closure.setDelegate(value);
////            closure.setResolveStrategy(Closure.DELEGATE_FIRST);
////            closure.call();
////            setProperty(name, value);
////        } else {
////            throw new IllegalArgumentException("No such field: " + name);
////        }
//    }
}


