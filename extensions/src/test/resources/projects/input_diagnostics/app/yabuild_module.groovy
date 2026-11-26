import com.github.kostyasha.yabuild.InputDiagnosticsTest.InputTask
import com.github.kostyasha.yabuild.InputDiagnosticsTest.SecretProvider
import com.github.kostyasha.yabuild.InputDiagnosticsTest.ProducerTask

tasks.register('badType', InputTask) { label = false }
tasks.register('missing', InputTask)
tasks.register('explicitNull', InputTask) { label = null }
tasks.register('unknownField', InputTask) { typo = 'unexpected' }
tasks.register('missingDirectory', InputTask) {
    label = 'valid'
    files = productsBuilder().includeDir('missing-input-dir')
}
tasks.register('producer', ProducerTask)
tasks.register('fromProducer', InputTask) { label = tasks.named('producer') }
tasks.register('privateInput', InputTask) {
    label = 'valid'
    privateInput = new SecretProvider()
}
