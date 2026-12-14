package dev.myah.api.network;

import java.io.IOException;
import java.net.InetAddress;
import java.net.Socket;
import java.net.URLConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/** Requires TLS 1.2+, retaining platform certificate and hostname verification. */
public final class TlsPolicy {
    private static final SSLSocketFactory FACTORY = createFactory();
    private static final SSLSocketFactory HTTPS_FACTORY = new ModernFactory(true);
    private TlsPolicy() { }

    private static SSLSocketFactory createFactory() {
        CryptoPolicy.initialize();
        return new ModernFactory(false);
    }

    public static void install() { HttpsURLConnection.setDefaultSSLSocketFactory(HTTPS_FACTORY); }
    public static SSLSocketFactory socketFactory() { return FACTORY; }

    public static void configure(URLConnection connection) {
        if (connection instanceof HttpsURLConnection) {
            ((HttpsURLConnection) connection).setSSLSocketFactory(HTTPS_FACTORY);
        }
    }

    static String[] protocols(String[] supported) throws IOException {
        List<String> result = new ArrayList<String>();
        List<String> available = Arrays.asList(supported);
        for (String protocol : new String[] {"TLSv1.3", "TLSv1.2"}) {
            if (available.contains(protocol)) {
                result.add(protocol);
            }
        }
        if (result.isEmpty()) {
            throw new IOException("TLS 1.2 or newer is required");
        }
        return result.toArray(new String[result.size()]);
    }

    private static final class ModernFactory extends SSLSocketFactory {
        private final boolean requirePeerHost;
        ModernFactory(boolean requirePeerHost) { this.requirePeerHost = requirePeerHost; }
        private SSLSocketFactory delegate() throws IOException {
            try { return BundledCrypto.tlsFactory(); }
            catch (java.security.GeneralSecurityException failure) {
                throw new IOException("Post-quantum TLS provider unavailable", failure);
            }
        }
        private SSLSocketFactory cipherFactory() {
            try { return delegate(); }
            catch (IOException failure) { throw new IllegalStateException("TLS provider unavailable", failure); }
        }
        private Socket configure(Socket socket) throws IOException {
            try {
                SSLSocket secure = (SSLSocket) socket;
                secure.setEnabledProtocols(protocols(secure.getSupportedProtocols()));
                return secure;
            } catch (IOException | RuntimeException failure) {
                socket.close();
                throw failure;
            }
        }
        @Override public String[] getDefaultCipherSuites() { return cipherFactory().getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return cipherFactory().getSupportedCipherSuites(); }
        @Override public Socket createSocket() throws IOException {
            if (requirePeerHost) {
                // Java 8 HTTPS otherwise sets the peer hostname only on Sun's own socket type.
                java.net.SocketException unsupported = new java.net.SocketException("Use a hostname-aware layered TLS socket");
                unsupported.initCause(new UnsupportedOperationException());
                throw unsupported;
            }
            return configure(delegate().createSocket());
        }
        @Override public Socket createSocket(Socket socket, String host, int port, boolean close) throws IOException {
            return configure(delegate().createSocket(socket, host, port, close));
        }
        @Override public Socket createSocket(String host, int port) throws IOException {
            return configure(delegate().createSocket(host, port));
        }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
            return configure(delegate().createSocket(host, port, local, localPort));
        }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException {
            return configure(delegate().createSocket(host, port));
        }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
            return configure(delegate().createSocket(host, port, local, localPort));
        }
    }
}
