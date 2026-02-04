package com.github.kostyasha.yabuild.api.io.filter;

import com.github.kostyasha.yabuild.api.io.Product;

import java.io.File;
import java.io.IOException;
import java.util.List;

public interface IncludeFilter extends Filter {
    void apply(List<Product> products, File baseDir) throws IOException;
}
