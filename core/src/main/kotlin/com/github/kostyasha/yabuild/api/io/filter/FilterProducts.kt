package com.github.kostyasha.yabuild.api.io.filter

import com.github.kostyasha.yabuild.api.io.Product
import java.io.File
import java.io.IOException

open class FilterProducts : IncludeFilter {
    @Throws(IOException::class)
    override fun apply(products: MutableList<Product>, baseDir: File?) {
    }
}
