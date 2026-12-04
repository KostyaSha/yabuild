package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.Features
import com.github.kostyasha.yabuild.api.TaskStatePaths
import com.github.kostyasha.yabuild.exceptions.ProductException
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.File
import java.io.IOException
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.ObjectStreamField
import java.io.Serial
import java.io.Serializable
import java.nio.file.Files
import java.nio.file.attribute.BasicFileAttributes
import java.time.Instant
import java.util.HashMap
import java.util.Objects
import org.apache.commons.codec.binary.Hex
import org.apache.commons.codec.digest.DigestUtils
import org.apache.commons.io.FileUtils

/**
 * new variant of Product.
 */
open class Product(src: String?, dst: String?) : Serializable {
    // Keep the accessor contract and the legacy on-disk field names.
    private var source = src
    private var destination = dst
    open val src: String? get() = source
    open val dst: String? get() = destination
    /**
     * Various file metadata.
     * TODO create custom Map with helper methods like 'getAsString()'.
     */
    private var meta: MutableMap<Any?, Any?>? = HashMap()

    // Preserve the serialized field and accessor for older snapshots and callers.
    private var mTime: Double? = null
    open fun getMTime(): Double? = mTime

    var modifiedAt: Instant? = null
        private set
    internal var fileSize: Long? = null
        private set

    /**
     * @return digestSHA field as is, without modifying product.
     */
    private var digestSHA: ByteArray? = null
    open val digest: ByteArray? get() = digestSHA

    @Transient
    open var dirty: Boolean? = false

    @Serial
    private fun writeObject(out: ObjectOutputStream) {
        val relative = (out as? TaskStatePaths.Stream)?.statePaths?.relative(source)
        val fields = out.putFields()
        // Keep the original value available to readers outside the build engine.
        fields.put("src", source)
        fields.put("dst", destination)
        fields.put("moduleRelativeSource", relative)
        fields.put("meta", meta)
        fields.put("mTime", mTime)
        fields.put("modifiedAt", modifiedAt)
        fields.put("fileSize", fileSize)
        fields.put("digestSHA", digestSHA)
        out.writeFields()
    }

    @Serial
    @Suppress("UNCHECKED_CAST")
    private fun readObject(input: ObjectInputStream) {
        val fields = input.readFields()
        source = fields.get("src", null) as String?
        val relative = fields.get("moduleRelativeSource", null) as String?
        if (relative != null && input is TaskStatePaths.Stream) source = input.statePaths.absolute(relative)
        destination = fields.get("dst", null) as String?
        meta = fields.get("meta", null) as MutableMap<Any?, Any?>?
        mTime = fields.get("mTime", null) as Double?
        modifiedAt = fields.get("modifiedAt", null) as Instant?
        fileSize = fields.get("fileSize", null) as Long?
        digestSHA = fields.get("digestSHA", null) as ByteArray?
    }

    constructor(from: Product) : this(from.src, from.dst, HashMap<Any?, Any?>(from.meta)) {
        copyFingerprintFrom(from)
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
    open fun fingerprint(refresh: Boolean): Product = fingerprintAgainst(null)

    internal fun fingerprintAgainst(previous: Product?): Product {
        val attributes = readAttributes()
        val modified = attributes.lastModifiedTime().toInstant()
        val size = attributes.size()
        val savedDigest = previous
            ?.takeIf { src == it.src && modified == it.modifiedAt && size == it.fileSize }
            ?.takeUnless { Features.isEnabled(Features.IGNORE_MATCHING_MTIME) }
            ?.digest
        if (savedDigest == null) refreshDigest() else digestSHA = savedDigest.clone()
        recordFileStamp(modified, size)
        return this
    }

    fun copyFingerprintFrom(source: Product): Product {
        require(src == source.src) { "Cannot copy a fingerprint from a different source file" }
        mTime = source.mTime
        modifiedAt = source.modifiedAt
        fileSize = source.fileSize
        digestSHA = source.digest?.clone()
        return this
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
        val attributes = readAttributes()
        // A standalone timestamp refresh does not revalidate an existing digest.
        val time = attributes.lastModifiedTime().toInstant()
        recordFileStamp(time, null)
    }

    private fun readAttributes(): BasicFileAttributes = try {
        Files.readAttributes(srcFile.toPath(), BasicFileAttributes::class.java)
    } catch (e: IOException) {
        throw ProductException(e)
    }

    private fun recordFileStamp(time: Instant, size: Long?) {
        modifiedAt = time
        fileSize = size
        mTime = time.epochSecond.toDouble() + time.nano / 1_000_000_000.0
    }

    open fun setMTime(mTime: Double?): Product {
        this.mTime = mTime
        modifiedAt = null
        fileSize = null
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
        fileSize = null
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
        fileSize = null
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
            refreshedVersion.fingerprintAgainst(this)
            return refreshedVersion.isChanged(this)
        }

    @get:Throws(ProductException::class)
    open val isChangedRefreshed: Boolean
        /**
         * If product changed it makes sense refresh it's mtime/digest.
         */
        get() {
            val oldProduct = Product(this)
            fingerprintAgainst(oldProduct)
            return isChanged(oldProduct)
        }

    /**
     * Refresh 'this' and compare to 'compareTo'
     *
     * @param compareTo is not modified
     */
    @Throws(ProductException::class)
    open fun isChangedRefreshed(compareTo: Product?): Boolean {
        fingerprintAgainst(compareTo)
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
        sb.append(", mTime=").append(modifiedAt ?: mTime)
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

        @Serial
        private val serialPersistentFields = arrayOf(
            ObjectStreamField("src", String::class.java),
            ObjectStreamField("dst", String::class.java),
            ObjectStreamField("moduleRelativeSource", String::class.java),
            ObjectStreamField("meta", Map::class.java),
            ObjectStreamField("mTime", Double::class.javaObjectType),
            ObjectStreamField("modifiedAt", Instant::class.java),
            ObjectStreamField("fileSize", Long::class.javaObjectType),
            ObjectStreamField("digestSHA", ByteArray::class.java)
        )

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
