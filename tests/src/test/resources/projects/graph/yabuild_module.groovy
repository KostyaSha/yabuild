def neverRun = { throw new AssertionError('graph executed a task') }

tasks.registerScripted('leaf', neverRun)
tasks.registerScripted('shared', ['leaf'], neverRun)
tasks.registerScripted('right', ['shared'], neverRun)
tasks.registerScripted('docs', neverRun)
tasks.registerScripted('dist', ['right', '//lib:left', 'docs'], neverRun)
tasks.registerScripted('unrelated', neverRun)
