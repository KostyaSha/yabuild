import com.github.kostyasha.yabuild.api.module.SourceScopeKind

sourceScopes {
    scope('integrationTest', SourceScopeKind.TEST) {
        java('checks/java')
        resources('checks/data')
    }
}
