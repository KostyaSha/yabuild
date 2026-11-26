package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.ChangeStatus
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange
import com.github.kostyasha.yabuild.exceptions.YABuildException
import java.io.Serial
import java.io.Serializable
import java.util.Objects

open class StringsProvider(strings: MutableList<String>?) : InputProvider<MutableList<String>>,
    FieldChange, Serializable {
    private val strings: MutableList<String>?

    init {
        this.strings = strings
    }

    override fun get(): MutableList<String>? {
        return strings
    }

    override fun equals(o: Any?): Boolean {
        if (this === o) return true
        if (o == null || javaClass != o.javaClass) return false
        val that = o as StringsProvider
        return strings == that.strings
    }

    override fun hashCode(): Int {
        return Objects.hashCode(strings)
    }

    @Throws(YABuildException::class)
    override fun processChange(newValue: Any?, oldValue: Any?, fieldName: String?): ChangeStatus? {
        if (newValue !is StringsProvider) {
            return null
        }
        if (oldValue == null) {
            return ChangeStatus.NEW
        }
        if (newValue == oldValue) {
            return ChangeStatus.UPTODATE
        }
        return ChangeStatus.CHANGED
    }

    companion object {
        @Serial
        private const val serialVersionUID = 1L

        @JvmStatic
        fun newStringsProvider(strings: MutableList<String>?): StringsProvider {
            return StringsProvider(strings)
        }

        @JvmStatic
        fun newStringsProvider(string: String?): StringsProvider {
            return StringsProvider(mutableListOf<String>(string!!))
        }
    }
}
