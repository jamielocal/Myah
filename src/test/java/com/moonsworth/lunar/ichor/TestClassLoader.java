package com.moonsworth.lunar.ichor;

import java.net.URL;
import java.net.URLClassLoader;

/** Exercises Lunar's public URLClassLoader contract without shipping Lunar code. */
public final class TestClassLoader extends URLClassLoader {
    public TestClassLoader() { super(new URL[0]); }
    @Override public void addURL(URL url) { super.addURL(url); }
}
