def javaPlugin = plugins.apply('java')
javaPlugin.jar.jarName = 'sample.jar'

sourceScopes {
    main {
        java 'code'
        resources 'assets'
    }
}
