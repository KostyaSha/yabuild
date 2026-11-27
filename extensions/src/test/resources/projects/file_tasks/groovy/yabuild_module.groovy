import com.github.kostyasha.yabuild.tasks.ZipTask
import com.github.kostyasha.yabuild.tasks.java.SyncTask

tasks.register('archive', ZipTask) {
    from = productsBuilder().includeDir('docs')
    name = 'guide'
}
tasks.register('dist', SyncTask) {
    from = [tasks.named('archive')]
    to = dir('output')
}
