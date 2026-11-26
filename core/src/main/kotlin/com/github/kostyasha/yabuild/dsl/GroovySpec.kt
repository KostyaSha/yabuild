package com.github.kostyasha.yabuild.dsl

import java.util.HashMap

abstract class GroovySpec
/** extends GroovyObjectSupport  */
{
    @JvmField
    protected var otherProperties: MutableMap<String, Any?> = HashMap()

    open fun getOtherProperties() = otherProperties

    open fun propertyMissing(name: String, value: Any?) {
        otherProperties.put(name, value)
    }

    /**
     * Allows custom TaskSpec contribute properties.
     */
    open fun postBind() {
    }

    companion object {
        @JvmStatic
        fun <T : GroovySpec> bindClosure(value: T, action: Any) {
            ScriptActions.invoke(action, value, value)
            value.postBind()
        }
    }
}
