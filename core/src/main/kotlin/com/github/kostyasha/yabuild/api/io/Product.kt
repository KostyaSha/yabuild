package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.exceptions.ProductException
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.io.Serial
import java.io.Serializable
import java.nio.file.attribute.FileTime
import java.util.HashMap
import java.util.Objects
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.io.FileUtils

/**
 * new variant of Product.
 */
open class Product(open val src: String?, open val dst: String?) : Serializable {
    /**
     * Various file metadata.
     * TODO create custom Map with helper methods like 'getAsString()'.
     */
    private var meta: MutableMap<Any?, Any?>? = HashMap()

    /**
     * @return mTime field as is, without modifying product.
     */
    // file content
    private var mTime: Double? = null
    open fun getMTime(): Double? = mTime

    /**
     * @return digestSHA field as is, without modifying product.
     */
    private var digestSHA: ByteArray? = null
    open val digest: ByteArray? get() = digestSHA

    @Transient
    private var fingerprintedAsInput = false

    @Transient
    open var dirty: Boolean? = false

    constructor(from: Product) : this(from.src, from.dst, HashMap<Any?, Any?>(from.meta)) {
        mTime = from.mTime
        digestSHA = from.digest?.clone()
    }

    constructor(src: String?, dst: String?, meta: MutableMap<*, *>?) : this(src, dst) {
        setMeta(meta)
    }

    @Synchronized
    open fun getMeta(): MutableMap<Any?, Any?> {
        return meta ?: HashMap()
    }

    // helper
    open fun getMetaString(key: String?): String? {
        return getMeta().get(key) as String?
    }

    @Suppress("UNCHECKED_CAST")
    open fun setMeta(meta: MutableMap<*, *>?): Product {
        this.meta = meta as MutableMap<Any?, Any?>?
        return this
    }

    open fun setMeta(key: String?, value: Any?): Product {
        meta!!.put(key, value)
        return this
    }

    /**
     * fingerprint (stamp?) file information: mtime + sha1.
     */
    @Throws(ProductException::class)
    open fun fingerprint(): Product = fingerprint(true)

    @Throws(ProductException::class)
    open fun fingerprint(refresh: Boolean): Product {
        refreshMTime()
        refreshDigest()
        return this
    }

    @Synchronized
    internal fun fingerprintInput() {
        // Refresh files declared as inputs on every build, while reusing fingerprints supplied by producers.
        if (digest == null || fingerprintedAsInput) {
            fingerprint()
            fingerprintedAsInput = true
        }
    }

    /**
     * TODO remove
     */
    open fun setDirty(): Product {
        this.dirty = true
        return this
    }

    open fun setDirty(dirty: Boolean?): Product {
        this.dirty = dirty
        return this
    }

    /**
     * @param refresh if true will be refreshed cached value.
     */
    @Throws(ProductException::class)
    open fun getMTime(refresh: Boolean): Double? {
        if (refresh || mTime == null) {
            refreshMTime()
        }
        return mTime
    }

    @Throws(ProductException::class)
    open fun refreshMTime() {
//            BasicFileAttributes attr = Files.readAttributes(getSrcFile().toPath(), BasicFileAttributes.class);
//            final FileTime fileTime = attr.lastModifiedTime();
        val fileTime: FileTime
        try {
            fileTime = FileUtils.lastModifiedFileTime(this.srcFile)
        } catch (e: IOException) {
            throw ProductException(e)
        }

        // TODO replace with Instant.class from FileTime.toInstant()
        mTime = fileTime.toInstant().getEpochSecond().toDouble() +
                fileTime.toInstant().getNano() / 1000000000.0 // works on java > 1.9
    }

    open fun setMTime(mTime: Double?): Product {
        this.mTime = mTime
        return this
    }

    open val srcFile: File
        get() = File(this.src)

    @Throws(ProductException::class)
    open fun getDigest(refresh: Boolean): ByteArray? {
        if (refresh || this.digest == null) {
            refreshDigest()
        }
        return this.digest
    }

    @Throws(ProductException::class)
    open fun refreshDigest() {
        try {
            digestSHA = DigestUtils("SHA").digest(this.srcFile)
        } catch (e: IOException) {
            throw ProductException(e)
        }
    }

    open val digestHex: String?
        /**
         * @return product's digest without refreshing it's value.
         */
        get() {
            if (Objects.isNull(this.digest)) {
                return null
            }
            return Hex.encodeHexString(this.digest)
        }

    open fun setDigest(digest: ByteArray?): Product {
        digestSHA = digest
        return this
    }

    //    public Product setDigest(ByteList digest)
    //    {
    //        if (isNull(digest))
    //        {
    //            digestSHA = null;
    //        } else
    //        {
    //            digestSHA = digest.getUnsafeBytes();
    //        }
    //        return this;
    //    }
    @get:Throws(ProductException::class)
    open val isChanged: Boolean
        /**
         * Doesn't change product state!
         * Compared to cloned&refreshed version.
         */
        get() {
            val refreshedVersion = Product(this)
            refreshedVersion.fingerprint()
            return refreshedVersion.isChanged(this)
        }

    @get:Throws(ProductException::class)
    open val isChangedRefreshed: Boolean
        /**
         * If product changed it makes sense refresh it's mtime/digest.
         */
        get() {
            val oldProduct = Product(this)
            fingerprint()
            return isChanged(oldProduct)
        }

    /**
     * Refresh 'this' and compare to 'compareTo'
     *
     * @param compareTo is not modified
     */
    @Throws(ProductException::class)
    open fun isChangedRefreshed(compareTo: Product?): Boolean {
        fingerprint()
        return isChanged(compareTo)
    }

    /**
     * `this` product are not modified!
     *
     * @param compareTo must not be modified, only comparedTo.
     */
    open fun isChanged(compareTo: Product?): Boolean {
        if (this === compareTo) return false
        return compareTo == null || this.digest == null || !digest.contentEquals(compareTo.digest) || (meta != compareTo.meta)
    }

    override fun toString(): String {
        val sb = StringBuilder("Product{")
        sb.append("src='").append(src).append('\'')
        sb.append(", dst='").append(dst).append('\'')
        sb.append(", meta=").append(meta)
        sb.append(", dirty=").append(dirty)
        sb.append(", mTime=").append(mTime)
        sb.append(", digestSHA=").append(this.digestHex)
        sb.append('}')
        return sb.toString()
    }

    @Throws(YABuildException::class)
    open fun copySrcFileFrom(srcp: Product) {
        try {
            FileUtils.copyFile(srcp.srcFile, this.srcFile, true)
        } catch (e: IOException) {
            throw YABuildException(e)
        }
    }

    companion object {
        @Serial
        private const val serialVersionUID = 1L

        /**
         * Create Product from File where dst is a filename.
         *
         * @param file File object
         */
        @JvmStatic
        fun newProduct(file: File): Product {
            if (!file.exists()) {
                throw YABuildException(String.format("File %s does not exist", file.getAbsolutePath()))
            }
            return newProduct(file.getAbsolutePath(), file.getName())
        }

        /**
         * Create Product from File where dst is a filename.
         *
         * @param file File object.
         * @param meta product's meta.
         */
        @JvmStatic
        fun newProduct(file: File, meta: MutableMap<*, *>?): Product {
            return newProduct(file.getAbsolutePath(), file.getName(), meta)
        }

        /**
         * Create Product from File.
         *
         * @param file File object.
         * @param dst  virtual file name.
         */
        @JvmStatic
        fun newProduct(file: File, dst: String?): Product {
            return newProduct(file.getAbsolutePath(), dst)
        }

        /**
         * Create Product.
         *
         * @param src absolute path to file.
         * @param dst virtual file name.
         */
        @JvmStatic
        fun newProduct(src: String?, dst: String?): Product {
            return Product(src, dst)
        }

        //    public static Product newProduct(String src, String dst, Object meta) {
        //        if (meta instanceof Map mt) {
        //            return new Product(src, dst, mt);
        //        }
        //        throw new IllegalArgumentException("Unknown 'meta' class type: " + meta.getClass());
        //    }
        @JvmStatic
        fun newProduct(file: File, dst: String?, meta: MutableMap<*, *>?): Product {
            return Product(file.getAbsolutePath(), dst, meta)
        }

        @JvmStatic
        fun newProduct(src: String?, dst: String?, meta: MutableMap<*, *>?): Product {
            return Product(src, dst, meta)
        }

        @JvmStatic
        fun withMeta(src: Product, additionalMeta: MutableMap<*, *>?): Product {
            val newMeta: HashMap<Any?, Any?> = HashMap<Any?, Any?>(src.getMeta())
            additionalMeta?.let { newMeta.putAll(it) }
            return Companion.newProduct(src.srcFile, src.dst, newMeta)
        }
    }
}
