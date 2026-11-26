package com.github.kostyasha.yabuild.tasks

import com.github.kostyasha.yabuild.api.AbstractTask
import com.github.kostyasha.yabuild.api.Input
import com.github.kostyasha.yabuild.api.Output
import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.api.io.ProductsBuilder
import com.github.kostyasha.yabuild.dsl.ScriptActions
import com.github.kostyasha.yabuild.dsl.Task
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.util.ArrayList

/**
 * This type of scripted may return only Products.
 */
@Task(incremental = true)
open class ProductsScriptedTask : AbstractTask() {
    @Input(required = false)
    var runAlways: Boolean = true

    @Input(required = false)
    @JvmField
    var exec: Any? = null

    @Output
    var bucket: MutableList<Product>? = null

    var t: MutableList<Any?> = ArrayList()

    @Throws(YABuildException::class, InterruptedException::class)
    override fun doBuild() {
        if (exec != null) {
//            final ProductsScriptedTaskSpec spec = new ProductsScriptedTaskSpec(this);
            // execute method in context of this Task
            // then '$taskName' will resolve
            ScriptActions.invoke(exec!!, this, this)

            bucket = AbstractTask.expandProducts(t)
        }
    }

    open fun productsBuilder(): ProductsBuilder {
        return ProductsBuilder.newProductsBuilder(getModule())
    }
    fun getExec() = exec

}
