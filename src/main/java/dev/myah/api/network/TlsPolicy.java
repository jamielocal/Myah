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
    private TlsPolicy() { }

    private static SSLSocketFactory createFactory() {
        CryptoPolicy.initialize();
        return new ModernFactory((SSLSocketFactory) SSLSocketFactory.getDefault());
    }

    public static void install() { HttpsURLConnection.setDefaultSSLSocketFactory(FACTORY); }
    public static SSLSocketFactory socketFactory() { return FACTORY; }

    public static void configure(URLConnection connection) {
        if (connection instanceof HttpsURLConnection) {
            ((HttpsURLConnection) connection).setSSLSocketFactory(FACTORY);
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
        private final SSLSocketFactory delegate;
        ModernFactory(SSLSocketFactory delegate) { this.delegate = delegate; }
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
        @Override public String[] getDefaultCipherSuites() { return delegate.getDefaultCipherSuites(); }
        @Override public String[] getSupportedCipherSuites() { return delegate.getSupportedCipherSuites(); }
        @Override public Socket createSocket() throws IOException { return configure(delegate.createSocket()); }
        @Override public Socket createSocket(Socket socket, String host, int port, boolean close) throws IOException {
            return configure(delegate.createSocket(socket, host, port, close));
        }
        @Override public Socket createSocket(String host, int port) throws IOException {
            return configure(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(String host, int port, InetAddress local, int localPort) throws IOException {
            return configure(delegate.createSocket(host, port, local, localPort));
        }
        @Override public Socket createSocket(InetAddress host, int port) throws IOException {
            return configure(delegate.createSocket(host, port));
        }
        @Override public Socket createSocket(InetAddress host, int port, InetAddress local, int localPort) throws IOException {
            return configure(delegate.createSocket(host, port, local, localPort));
        }
    }
}
