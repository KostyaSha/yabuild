package com.github.kostyasha.yabuild.api.io.filter

import com.github.kostyasha.yabuild.api.io.Product
import java.io.File
import java.io.IOException

interface IncludeFilter : Filter {
    @Throws(IOException::class)
    fun apply(products: MutableList<Product>, baseDir: File?)
}
