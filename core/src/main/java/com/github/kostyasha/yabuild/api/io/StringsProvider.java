package com.github.kostyasha.yabuild.api.io;

import com.github.kostyasha.yabuild.api.ChangeStatus;
import com.github.kostyasha.yabuild.api.io.field.change.FieldChange;
import com.github.kostyasha.yabuild.exceptions.YABuildException;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

public class StringsProvider implements InputProvider<List<String>>, FieldChange, Serializable {
    @Serial
    private static final long serialVersionUID = 1L;

    private List<String> strings;

    public StringsProvider(List<String> strings) {
        this.strings = strings;
    }

    public List<String> get() {
        return strings;
    }

    public static StringsProvider newStringsProvider(List<String> strings) {
        return new StringsProvider(strings);
    }

    public static StringsProvider newStringsProvider(String string) {
        return new StringsProvider(Collections.singletonList(string));
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        StringsProvider that = (StringsProvider) o;
        return Objects.equals(strings, that.strings);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(strings);
    }

    @Override
    public ChangeStatus processChange(Object newValue, Object oldValue, String fieldName) throws YABuildException {
        if (!(newValue instanceof StringsProvider strp)) {
            return null;
        }
        if (oldValue == null) {
            return ChangeStatus.NEW;
        }
        if (strp.equals(oldValue)) {
            return ChangeStatus.UPTODATE;
        }
        return ChangeStatus.CHANGED;
    }
}
