package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.exceptions.YABuildException;
import com.github.kostyasha.yabuild.exceptions.ProductException;
import org.apache.commons.codec.binary.Hex;
import org.apache.commons.codec.digest.DigestUtils;
import org.apache.commons.io.FileUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.Serial;
import java.io.Serializable;
import java.nio.file.attribute.FileTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import static java.util.Objects.isNull;

/**
 * new variant of Product.
 */
public class Product implements Serializable {
    private static final Logger log = LoggerFactory.getLogger(Product.class);

    @Serial
    private static final long serialVersionUID = 1L;

    // TODO add context path project/module
    /**
     * Absolute path to physical file.
     */
    final String src;

    /**
     * virtual file name.
     */
    final String dst;

    /**
     * Various file metadata.
     * TODO create custom Map with helper methods like 'getAsString()'.
     */
    Map meta = new HashMap<>();

    // file content
    private Double mTime;
    // digest
    private byte[] digestSHA;

    transient Boolean dirty = false;

    /**
     * Create Product from File where dst is a filename.
     *
     * @param file File object
     */
    public static Product newProduct(final File file) {
        if (!file.exists()) {
            throw new YABuildException(String.format("File %s does not exist", file.getAbsolutePath()));
        }
        return newProduct(file.getAbsolutePath(), file.getName());
    }

    /**
     * Create Product from File where dst is a filename.
     *
     * @param file File object.
     * @param meta product's meta.
     */
    public static Product newProduct(final File file, final Map meta) {
        return newProduct(file.getAbsolutePath(), file.getName(), meta);
    }

    /**
     * Create Product from File.
     *
     * @param file File object.
     * @param dst  virtual file name.
     */
    public static Product newProduct(final File file, final String dst) {
        return newProduct(file.getAbsolutePath(), dst);
    }

    /**
     * Create Product.
     *
     * @param src absolute path to file.
     * @param dst virtual file name.
     */
    public static Product newProduct(final String src, final String dst) {
        return new Product(src, dst);
    }

//    public static Product newProduct(String src, String dst, Object meta) {
//        if (meta instanceof Map mt) {
//            return new Product(src, dst, mt);
//        }
//        throw new IllegalArgumentException("Unknown 'meta' class type: " + meta.getClass());
//    }

    public static Product newProduct(final File file, final String dst, final Map meta) {
        return new Product(file.getAbsolutePath(), dst, meta);
    }

    public static Product newProduct(final String src, final String dst, final Map meta) {
        return new Product(src, dst, meta);
    }

    public static Product withMeta(final Product src, final Map additionalMeta) {
        final HashMap newMeta = new HashMap<>(src.getMeta());
        newMeta.putAll(additionalMeta);
        return newProduct(src.getSrcFile(), src.getDst(), newMeta);
    }

    public Product(Product from) {
        this(from.src, from.dst, new HashMap<>(from.meta));
        mTime = from.mTime;
        digestSHA = from.digestSHA == null ? null : from.digestSHA.clone();
    }

    public Product(final String src, final String dst) {
        this.src = src;
        this.dst = dst;
    }

    public Product(final String src, final String dst, final Map meta) {
        this.src = src;
        this.dst = dst;
        this.meta = meta;
    }

    public synchronized Map getMeta() {
        return meta == null ? new HashMap<>() : meta;
    }

    // helper
    public String getMetaString(final String key) {
        return (String) getMeta().get(key);
    }

    public Product setMeta(final Map meta) {
        this.meta = meta;
        return this;
    }

    public Product setMeta(final String key, Object value) {
        meta.put(key, value);
        return this;
    }


    public Product fingerprint() throws ProductException {
        return fingerprint(true);
    }

    /**
     * fingerprint (stamp?) file information: mtime + sha1.
     */
    public Product fingerprint(boolean refresh) throws ProductException {
        refreshMTime();
        refreshDigest();
        return this;
    }

    public Boolean getDirty() {
        return dirty;
    }

    /**
     * TODO remove
     */
    public Product setDirty() {
        this.dirty = true;
        return this;
    }

    public Product setDirty(Boolean dirty) {
        this.dirty = dirty;
        return this;
    }

    /**
     * @return mTime field as is, without modifying product.
     */
    public Double getMTime() {
        return mTime;
    }

    /**
     * @param refresh if true will be refreshed cached value.
     */
    public Double getMTime(boolean refresh) throws ProductException {
        if (refresh || mTime == null) {
            refreshMTime();
        }
        return mTime;
    }

    public void refreshMTime() throws ProductException {
//            BasicFileAttributes attr = Files.readAttributes(getSrcFile().toPath(), BasicFileAttributes.class);
//            final FileTime fileTime = attr.lastModifiedTime();
        final FileTime fileTime;
        try {
            fileTime = FileUtils.lastModifiedFileTime(getSrcFile());
        } catch (IOException e) {
            throw new ProductException(e);
        }

        // mbuild2 mtime
        // TODO replace with Instant.class from FileTime.toInstant()
        mTime = (double) fileTime.toInstant().getEpochSecond() +
                fileTime.toInstant().getNano() / 1_000_000_000.0; // works on java > 1.9
    }

    public Product setMTime(Double mTime) {
        this.mTime = mTime;
        return this;
    }

    public String getSrc() {
        return src;
    }

    public File getSrcFile() {
        return new File(getSrc());
    }

    public String getDst() {
        return dst;
    }

    /**
     * @return digestSHA field as is, without modifying product.
     */
    public byte[] getDigest() {
        return digestSHA;
    }


    public byte[] getDigest(boolean refresh) throws ProductException {
        if (refresh || digestSHA == null) {
            refreshDigest();
        }
        return digestSHA;
    }

    public void refreshDigest() throws ProductException {
        try {
            digestSHA = new DigestUtils("SHA").digest(getSrcFile());
        } catch (IOException e) {
            throw new ProductException(e);
        }
    }

    /**
     * @return product's digest without refreshing it's value.
     */
    public String getDigestHex() {
        if (isNull(digestSHA)) {
            return null;
        }
        return Hex.encodeHexString(digestSHA);
    }

    public Product setDigest(byte[] digest) {
        this.digestSHA = digest;
        return this;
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


    /**
     * Doesn't change product state!
     * Compared to cloned&refreshed version.
     */
    public boolean isChanged() throws ProductException {
        Product refreshedVersion = new Product(this);
        refreshedVersion.fingerprint();
        return refreshedVersion.isChanged(this);
    }

    /**
     * If product changed it makes sense refresh it's mtime/digest.
     */
    public boolean isChangedRefreshed() throws ProductException {
        final Product oldProduct = new Product(this);
        fingerprint();
        return isChanged(oldProduct);
    }

    /**
     * Refresh 'this' and compare to 'compareTo'
     *
     * @param compareTo is not modified
     */
    public boolean isChangedRefreshed(final Product compareTo) throws ProductException {
        fingerprint();
        return isChanged(compareTo);
    }

    /**
     * `this` product are not modified!
     *
     * @param compareTo must not be modified, only comparedTo.
     */
    public boolean isChanged(final Product compareTo) {
        if (compareTo == null) return true;
        if (compareTo.equals(this)) return false;

        Product other = compareTo;
        if (other == this) {
            // For example content changed, so mtime/hash changed
            // we can't modify internal state, so clone object
            other = new Product(compareTo);
        }

        boolean changed = false;

        if (mTime == null && other.mTime == null) {
            changed = true;
        }
        if (digestSHA == null && other.digestSHA == null) {
            changed = true;
        }

        if (!changed && !meta.equals(other.meta)) {
            changed = true;
        }

        if (!changed && !getMTime().equals(other.getMTime())) {
//            changed = true;
            // note other product may not be initialised, then mtime/hash may be null.
            if (!Arrays.equals(getDigest(), other.getDigest())) {
                changed = true;
            }
        }

//        // note other product may not be initialised, then mtime/hash may be null.
//        if (!changed && !Arrays.equals(getDigest(), other.getDigest())) {
//            changed = true;
//        }

        if (changed) {
            log.debug("[MDEBUG] src {}", src);
            log.debug("[MDEBUG] dst {}", dst);
            log.debug("[MDEBUG] meta.equals?(other.meta): {}", meta.equals(other.meta));
            log.debug("[MDEBUG] p.meta:     {}", meta);
            log.debug("[MDEBUG] other.meta: {}", other.meta);

            log.debug("[MDEBUG] p.mtime(product):       {}", mTime);
            log.debug("[MDEBUG] other.mtime(product):   {}", other.mTime);

            log.debug("[MDEBUG] this.hex_digest:  {}", getDigestHex());
            log.debug("[MDEBUG] other.hex_digest: {}", other.getDigestHex());
        }

        return changed;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("Product{");
        sb.append("src='").append(src).append('\'');
        sb.append(", dst='").append(dst).append('\'');
        sb.append(", meta=").append(meta);
        sb.append(", dirty=").append(dirty);
        sb.append(", mTime=").append(mTime);
        sb.append(", digestSHA=").append(getDigestHex());
        sb.append('}');
        return sb.toString();
    }

    public void copySrcFileFrom(Product srcp) throws YABuildException {
        try {
            FileUtils.copyFile(srcp.getSrcFile(), getSrcFile(), true);
        } catch (IOException e) {
            throw new YABuildException(e);
        }
    }
}
