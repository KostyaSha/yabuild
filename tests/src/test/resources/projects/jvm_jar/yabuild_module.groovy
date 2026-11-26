import com.github.kostyasha.yabuild.tasks.jvm.FatJarTask
import com.github.kostyasha.yabuild.tasks.jvm.JvmJarTask

tasks.register('library', JvmJarTask) {
    sources = ['code/Hello.java']
    resources = ['assets']
    release = '11'
    jarName = 'library.jar'
}

tasks.register('bundle', FatJarTask) {
    depends('library')
    moduleJars = ['library']
    archives = ['external.jar']
    jarName = 'application.jar'
    mainClass = 'Hello'
    manifestAttributes = ['Implementation-Title': 'Test application']
}
