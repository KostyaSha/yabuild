package com.github.kostyasha.yabuild.dsl;

import org.codehaus.groovy.ast.expr.Expression;
import org.codehaus.groovy.control.customizers.SecureASTCustomizer;

public class DSLAllowedExpressionChecker implements SecureASTCustomizer.ExpressionChecker {
    @Override
    public boolean isAuthorized(Expression expression) {
        return true;
    }
}
