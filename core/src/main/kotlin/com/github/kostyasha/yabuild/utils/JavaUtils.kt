package com.github.kostyasha.yabuild.utils

import com.github.kostyasha.yabuild.api.io.Product
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException
import com.github.kostyasha.yabuild.utils.JavaUtils.JavaCmdBuilder
import java.io.File
import java.util.ArrayList
import java.util.stream.Collectors

object JavaUtils {
    @Throws(ProductsProviderException::class)
    @JvmStatic
    fun createClassPath(products: MutableList<Product>): String {
        return products.stream()
            .map<String> { obj: Product? -> obj!!.src }
            .map<String> { str: String? -> "\"" + str + "\"" }
            .collect(Collectors.joining(":"))
    }

    //     def java_cmd(p = {})
    //    p = p.clone
    //    headless = p.delete(:headless)
    //    java_opts = p.delete(:java_opts)
    //    file_encoding = p.delete(:file_encoding) { 'UTF-8' }
    //
    //    home = jdk_home
    //    cmd = [ jdk_env, File.join(home, 'bin', 'java') ]
    //    cmd << java_opts unless java_opts.nil?
    //    cmd << "-Xmx#{p.delete(:max_mem)}" if p[:max_mem]
    //    cmd << "-Djava.awt.headless=#{headless}" unless headless.nil?
    //
    //    cmd << "-Dfile.encoding=#{file_encoding}" unless file_encoding.nil?
    //    raise "unknown options: #{p.inspect}" if p.size > 0
    //    cmd
    //  end
    open class JavaCmdBuilder {
        private var javaHome: String? = null
        private var headless: Boolean? = true
        private var javaOpts: MutableList<String>? = null
        private var maxMem: String? = null
        private var fileEncoding: String? = "UTF-8"

        open fun setJavaHome(javaHome: String?): JavaCmdBuilder {
            this.javaHome = javaHome
            return this
        }

        open fun setHeadless(headless: Boolean?): JavaCmdBuilder {
            this.headless = headless
            return this
        }

        open fun setJavaOpts(javaOpts: MutableList<String>?): JavaCmdBuilder {
            this.javaOpts = javaOpts
            return this
        }

        open fun setMaxMem(maxMem: String?): JavaCmdBuilder {
            this.maxMem = maxMem
            return this
        }

        open fun setFileEncoding(fileEncoding: String?): JavaCmdBuilder {
            this.fileEncoding = fileEncoding
            return this
        }

        open fun get(): MutableList<String> {
            val cmd = ArrayList<String>()
            val javaFile = File(javaHome, "bin/java")
            cmd.add(javaFile.getAbsolutePath())
            if (javaOpts != null) {
                cmd.addAll(javaOpts!!)
            }
            if (maxMem != null) {
                cmd.add("-Xmx" + maxMem)
            }
            if (headless != null) {
                cmd.add("-Djava.awt.headless=" + headless)
            }
            if (fileEncoding != null) {
                cmd.add("-Dfile.encoding=" + fileEncoding)
            }

            return cmd
        }

        companion object {
            @JvmStatic
            fun newJavaCmd(): JavaCmdBuilder {
                return JavaCmdBuilder()
            }
        }
    }
}
