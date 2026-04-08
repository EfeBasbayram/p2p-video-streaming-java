public class PeerEndpoint {
    public final String host;
    public final int port;

    public PeerEndpoint(String host, int port) {
        this.host = host;
        this.port = port;
    }

    @Override
    public String toString() {
        return host + ":" + port;
    }
}
