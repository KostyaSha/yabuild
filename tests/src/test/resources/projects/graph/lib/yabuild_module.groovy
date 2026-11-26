tasks.registerScripted('left', ['//:shared']) {
    throw new AssertionError('graph executed a task')
}
