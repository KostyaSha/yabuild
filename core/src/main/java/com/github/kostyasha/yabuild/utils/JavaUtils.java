package com.github.kostyasha.yabuild.utils;

import com.github.kostyasha.yabuild.api.io.Product;
import com.github.kostyasha.yabuild.exceptions.ProductsProviderException;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

public class JavaUtils {
    private JavaUtils() {
    }
    public static String createClassPath(List<Product> products) throws ProductsProviderException {
        return products.stream()
                .map(Product::getSrc)
                .map(str -> "\"" + str + "\"")
                .collect(Collectors.joining(":"));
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


    public static class JavaCmdBuilder {
        private String javaHome;
        private Boolean headless = true;
        private List<String> javaOpts;
        private String maxMem;
        private String fileEncoding = "UTF-8";

        public static JavaCmdBuilder newJavaCmd() {
            return new JavaCmdBuilder();
        }

        public JavaCmdBuilder setJavaHome(String javaHome) {
            this.javaHome = javaHome;
            return this;
        }

        public JavaCmdBuilder setHeadless(Boolean headless) {
            this.headless = headless;
            return this;
        }

        public JavaCmdBuilder setJavaOpts(List<String> javaOpts) {
            this.javaOpts = javaOpts;
            return this;
        }

        public JavaCmdBuilder setMaxMem(String maxMem) {
            this.maxMem = maxMem;
            return this;
        }

        public JavaCmdBuilder setFileEncoding(String fileEncoding) {
            this.fileEncoding = fileEncoding;
            return this;
        }

        public List<String> get() {
            final ArrayList<String> cmd = new ArrayList<>();
            final File javaFile = new File(javaHome, "bin/java");
            cmd.add(javaFile.getAbsolutePath());
            if (javaOpts != null) {
                cmd.addAll(javaOpts);
            }
            if (maxMem != null) {
                cmd.add("-Xmx" + maxMem);
            }
            if (headless != null) {
                cmd.add("-Djava.awt.headless=" + headless);
            }
            if (fileEncoding != null) {
                cmd.add("-Dfile.encoding=" + fileEncoding);
            }

            return cmd;
        }
    }

}
