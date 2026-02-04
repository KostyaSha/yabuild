package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.ChangeStatus;

import java.io.Serial;
import java.io.Serializable;

public class StringProvider implements InputProvider<String>, OutputProvider<String>, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    transient private Object oldValue;

    String value;

    public StringProvider(String value) {
        this.value = value;
    }

    public static StringProvider newStringProvider(String str) {
        return new StringProvider(str);
    }

    public String get() {
        return value;
    }

    public ChangeStatus compareToOld(Object oldValue) {
        if (oldValue instanceof StringProvider strpOld){
            if (value != null) {
                if (value.equals(strpOld.value)) {
                    return ChangeStatus.UPTODATE;
                } else {
                    return ChangeStatus.CHANGED;
                }
            } else {
                if (strpOld.value != null) {
                    return ChangeStatus.CHANGED;
                } else {
                    return ChangeStatus.UPTODATE;
                }
            }
        } else {
            // type change
            return ChangeStatus.CHANGED;
        }
    }

    public void setOldValue(Object oldValue) {
        this.oldValue = oldValue;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder("StringProvider{");
        sb.append("value='").append(value).append('\'');
        sb.append('}');
        return sb.toString();
    }
}
