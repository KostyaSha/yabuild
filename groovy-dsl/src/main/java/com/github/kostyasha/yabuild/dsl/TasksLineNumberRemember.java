package com.github.kostyasha.yabuild.dsl;

import org.codehaus.groovy.ast.Variable;
import org.codehaus.groovy.ast.expr.ArgumentListExpression;
import org.codehaus.groovy.ast.expr.ConstantExpression;
import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.ast.expr.MethodCallExpression;
import org.codehaus.groovy.ast.expr.VariableExpression;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

import static java.util.Arrays.asList;

public class TasksLineNumberRemember implements SecureASTCustomizer.ExpressionChecker {
    public static final Logger log = LoggerFactory.getLogger(TasksLineNumberRemember.class);
    private static final List<String> registerMethods = asList("register", "registerScripted", "registerLegacy");
    private final Map<String, Integer> lineMapping;

    public TasksLineNumberRemember(Map<String, Integer> lineMapping) {
        this.lineMapping = lineMapping;
    }

    @Override
    public boolean isAuthorized(Expression expression) {
        if (expression instanceof MethodCallExpression mce) {
            if (mce.getObjectExpression() instanceof VariableExpression ve) {
                final Variable accessedVariable = ve.getAccessedVariable();
                if (accessedVariable != null) {
                    final String name = accessedVariable.getName();
                    if ("tasks".equals(name)) { // dealing with "tasks" variable call
                        if (mce.getMethod() instanceof ConstantExpression ce) {
                            final String methodName = (String) ce.getValue();
                            if (registerMethods.contains(methodName)) { // task registration
                                if (mce.getArguments() instanceof ArgumentListExpression ale) {
                                    for (Expression taskNameExp : ale.getExpressions()) {
                                        // only
                                        if (taskNameExp instanceof ConstantExpression taskNameCE) {
                                            lineMapping.put((String) taskNameCE.getValue(), mce.getLineNumber());
                                            break;
                                        }
                                    }
                                } else {
                                    log.trace("Unknown argument type {}", mce.getArguments());
                                }
                            } else {
                                log.trace("Non register method {}", methodName);
                            }
                        } else {
                            log.trace("Non ConstantExpression method {}", mce);
                        }
                    }
                } else {
                    log.trace("accessed variable == null");
                }
            } else {
                log.trace("non VariableExpression {}", mce.getObjectExpression());
            }
        }
        return true;
    }
}
