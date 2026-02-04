package com.github.kostyasha.yabuild.utils;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.URL;
import java.net.URLConnection;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Set;

public class ClassFinder {


//    /**
//     * Parse the content of the given URL as a provider-configuration file.
//     */
//    private Iterator<String> parse(URL u) {
//        Set<String> names = new LinkedHashSet<>(); // preserve insertion order
//        try {
//            URLConnection uc = u.openConnection();
//            uc.setUseCaches(false);
//            try (InputStream in = uc.getInputStream();
//                 BufferedReader r
//                         = new BufferedReader(new InputStreamReader(in, UTF_8.INSTANCE)))
//            {
//                int lc = 1;
//                while ((lc = parseLine(u, r, lc, names)) >= 0);
//            }
//        } catch (IOException x) {
//            fail(service, "Error accessing configuration file", x);
//        }
//        return names.iterator();
//    }
//
//    private int parseLine(URL u, BufferedReader r, int lc, Set<String> names)
//            throws IOException
//    {
//        String ln = r.readLine();
//        if (ln == null) {
//            return -1;
//        }
//        int ci = ln.indexOf('#');
//        if (ci >= 0) ln = ln.substring(0, ci);
//        ln = ln.trim();
//        int n = ln.length();
//        if (n != 0) {
//            if ((ln.indexOf(' ') >= 0) || (ln.indexOf('\t') >= 0))
//                fail(service, u, lc, "Illegal configuration-file syntax");
//            int cp = ln.codePointAt(0);
//            if (!Character.isJavaIdentifierStart(cp))
//                fail(service, u, lc, "Illegal provider-class name: " + ln);
//            int start = Character.charCount(cp);
//            for (int i = start; i < n; i += Character.charCount(cp)) {
//                cp = ln.codePointAt(i);
//                if (!Character.isJavaIdentifierPart(cp) && (cp != '.'))
//                    fail(service, u, lc, "Illegal provider-class name: " + ln);
//            }
//            if (providerNames.add(ln)) {
//                names.add(ln);
//            }
//        }
//        return lc + 1;
//    }
}
