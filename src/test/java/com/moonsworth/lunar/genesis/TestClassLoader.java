package com.moonsworth.lunar.genesis;

import java.net.URL;
import java.net.URLClassLoader;

/** Models the live client loader's Ichor interface without depending on obfuscated class names. */
public final class TestClassLoader extends URLClassLoader implements com.moonsworth.lunar.ichor.api.TestLoaderApi {
    public TestClassLoader() { super(new URL[0]); }
    @Override public void addURL(URL url) { super.addURL(url); }
}
