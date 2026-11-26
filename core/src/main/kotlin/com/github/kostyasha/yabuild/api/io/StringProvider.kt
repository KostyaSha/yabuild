package com.github.kostyasha.yabuild.api.io

import com.github.kostyasha.yabuild.api.ChangeStatus
import java.io.Serial
import java.io.Serializable

open class StringProvider(value: String?) : InputProvider<String>, OutputProvider<String>,
    Serializable {
    @Transient
    private var oldValue: Any? = null

    var value: String?

    init {
        this.value = value
    }

    override fun get(): String? {
        return value
    }

    open fun compareToOld(oldValue: Any?): ChangeStatus {
        if (oldValue is StringProvider) {
            if (value != null) {
                if (value == oldValue.value) {
                    return ChangeStatus.UPTODATE
                } else {
                    return ChangeStatus.CHANGED
                }
            } else {
                if (oldValue.value != null) {
                    return ChangeStatus.CHANGED
                } else {
                    return ChangeStatus.UPTODATE
                }
            }
        } else {
            // type change
            return ChangeStatus.CHANGED
        }
    }

    open fun setOldValue(oldValue: Any?) {
        this.oldValue = oldValue
    }

    override fun toString(): String {
        val sb = StringBuilder("StringProvider{")
        sb.append("value='").append(value).append('\'')
        sb.append('}')
        return sb.toString()
    }

    companion object {
        @Serial
        private const val serialVersionUID = 1L

        @JvmStatic
        fun newStringProvider(str: String?): StringProvider {
            return StringProvider(str)
        }
    }
}
