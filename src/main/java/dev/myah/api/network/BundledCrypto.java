package dev.myah.api.network;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.Provider;
import java.security.KeyStore;
import java.security.SecureRandom;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManagerFactory;

/** Private provider instance; never changes the game's global cryptography providers. */
public final class BundledCrypto {
    private static Provider provider;
    private static URLClassLoader loader;
    private static SSLSocketFactory tlsFactory;

    private BundledCrypto() { }

    public static synchronized Provider provider() throws GeneralSecurityException, IOException {
        if (provider != null) return provider;
        Path directory = Files.createTempDirectory("myah-crypto-");
        directory.toFile().deleteOnExit();
        URL[] jars = new URL[3];
        String[] names = {"bcprov.jar", "bcutil.jar", "bctls.jar"};
        for (int index = 0; index < names.length; index++) {
            Path jar = directory.resolve(names[index]);
            jar.toFile().deleteOnExit();
            try (InputStream source = BundledCrypto.class.getResourceAsStream("/dev/myah/crypto/" + names[index])) {
                if (source == null) throw new IOException("Bundled crypto provider is missing");
                Files.copy(source, jar, StandardCopyOption.REPLACE_EXISTING);
            }
            jars[index] = jar.toUri().toURL();
        }
        loader = new URLClassLoader(jars,
            ClassLoader.getSystemClassLoader().getParent());
        try {
            provider = (Provider) Class.forName("org.bouncycastle.jce.provider.BouncyCastleProvider", true, loader)
                .getDeclaredConstructor().newInstance();
            return provider;
        } catch (ReflectiveOperationException | LinkageError failure) {
            loader.close();
            throw new GeneralSecurityException("ML-DSA provider could not initialize", failure);
        }
    }

    /** BCJSSE 1.87 prefers X25519MLKEM768, with classical groups for older servers. */
    static synchronized SSLSocketFactory tlsFactory() throws GeneralSecurityException, IOException {
        if (tlsFactory != null) return tlsFactory;
        Provider crypto = provider();
        try {
            Provider jsse = (Provider) Class.forName("org.bouncycastle.jsse.provider.BouncyCastleJsseProvider", true, loader)
                .getConstructor(boolean.class, Provider.class).newInstance(false, crypto);
            TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            trust.init((KeyStore) null);
            SSLContext context = SSLContext.getInstance("TLS", jsse);
            context.init(null, trust.getTrustManagers(), new SecureRandom());
            tlsFactory = context.getSocketFactory();
            return tlsFactory;
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new GeneralSecurityException("Post-quantum TLS could not initialize", failure);
        }
    }
}
