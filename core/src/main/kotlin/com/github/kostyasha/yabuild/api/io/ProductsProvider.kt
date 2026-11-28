package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.TaskInstance
import com.github.kostyasha.yabuild.api.TaskInstancesDependency
import com.github.kostyasha.yabuild.api.TaskParent
import com.github.kostyasha.yabuild.api.io.filter.Filter
import com.github.kostyasha.yabuild.api.io.filter.IncludeFilter
import com.github.kostyasha.yabuild.api.module.Module
import com.github.kostyasha.yabuild.exceptions.ProductException
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException
import com.github.kostyasha.yabuild.exceptions.YABuildException
import com.github.kostyasha.yabuild.utils.ProductUtils
import java.io.IOException
import java.io.Serial
import java.io.Serializable
import java.util.ArrayList
import java.util.Collections
import java.util.LinkedList
import java.util.WeakHashMap

/**
 * Holds List of products as a result for Task @Input or @Output.
 * Before fields initialization contains definitions for future materialized products.
 * I.e.:
 * -
 */
open class ProductsProvider private constructor(@Transient open val taskParent: TaskParent) : InputProvider<MutableList<Product>>, TaskInstancesDependency, Serializable {
    @Transient
    var actions: MutableList<Filter> = LinkedList()

    //    transient private String baseDir = "";
    @Transient
    var futureProducts: MutableList<Any?> = ArrayList()

    @JvmField
    protected var products: MutableList<Product>? = ArrayList()

    @Transient
    private var previousFingerprints: Map<String?, Product>? = null

    constructor(taskParent: TaskParent, products: MutableList<Product>, actions: MutableList<Filter>) : this(taskParent) {
        ProductUtils.verifyListContainsProducts(products)
        this.products!!.addAll(products)
        this.actions = actions
    }

    constructor(taskParent: TaskParent, products: MutableList<Product>?) : this(taskParent) {
        this.products = products
    }

    constructor(module: Module) : this(module as TaskParent)

    //    public ProductsProvider(TaskParent module,List<Filter> actions) {
    //        this.module = module;
    //        this.baseDir = baseDir;
    //        this.actions = actions;
    //    }
    /**
     * Must be called only when all dependencies are built.
     * @return
     * @throws YABuildException
     */
    @Synchronized
    @Throws(YABuildException::class)
    open fun build(): ProductsProvider {
        materializeProducts()
        try {
            for (product in products!!) {
                synchronized(product) {
                    if (product.digest == null || product in filesToRefresh) {
                        fingerprintInput(product)
                        filesToRefresh.add(product)
                    }
                }
            }
        } catch (e: ProductException) {
            throw ProductsProviderException(e)
        }
        return this
    }

    /** Resolve file definitions before comparison, leaving the checksums to build(). */
    @Synchronized
    internal fun materializeProducts(): ProductsProvider {
        if (!products.isNullOrEmpty()) return this

        // start with empty array for reruns
        this.products = ArrayList<Product>()

        // fill products from the file definitions
        val baseDir = taskParent.dir("")
        for (filter in actions) {
            if (filter is IncludeFilter) {
                try {
                    filter.apply(products!!, baseDir)
                } catch (e: IOException) {
                    throw ProductsProviderException(e)
                }
            }
        }
        actions.clear()

        for (o in futureProducts) {
            products!!.addAll(ProductUtils.expand(o))
        }
        futureProducts.clear()

        filesToRefresh.addAll(products!!)
        return this
    }

    @Synchronized
    internal fun buildForComparison(previous: ProductsProvider?) {
        previousFingerprints = previous?.savedProducts?.associateBy { it.src }
        try {
            build()
        } finally {
            previousFingerprints = null
        }
    }

    protected fun fingerprintInput(product: Product): Product =
        product.fingerprintAgainst(previousFingerprints?.get(product.src) ?: product)

    @Synchronized
    @Throws(YABuildException::class)
    override fun get(): MutableList<Product> {
        if (products == null) {
            build()
        }
        return products!!
    }

    /** Returns the label shown in input change messages, including for removed products. */
    open fun describeProduct(product: Product): String = checkNotNull(product.dst)

    internal val savedProducts: List<Product>? get() = products

    @get:Throws(YABuildException::class)
    open val isEmpty: Boolean
        get() = get()!!.isEmpty()

    override fun toString(): String {
        val sb = StringBuilder("ProductsProvider{")
        sb.append("products=").append(products)
        sb.append('}')
        return sb.toString()
    }

    override val taskInstances: MutableList<TaskInstance> get() {
        val deps = ArrayList<TaskInstance>()
        for (o in futureProducts) {
            if (o is TaskInstance) {
                deps.add(o)
            } else if (o is Product) {
                // do nothing
            } else if (o is TaskInstancesDependency) {
                deps.addAll(o.taskInstances)
            } else {
                throw RuntimeException("Unkown dependency type")
            }
        }
        return deps
    }

    open fun addFutureProduct(obj: Any?) {
        futureProducts.add(obj)
    }

    companion object {
        // Multiple providers can share a declared file. Keep its refresh policy for the product's lifetime.
        private val filesToRefresh = Collections.synchronizedSet(
            Collections.newSetFromMap(WeakHashMap<Product, Boolean>())
        )

        @Serial
        private const val serialVersionUID = 1L
    }
}
