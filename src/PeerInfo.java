import java.net.InetAddress;

public class PeerInfo {
    public String peerId;
    public InetAddress address;
    public int tcpPort;
    public long lastSeen;

    public PeerInfo(String peerId, InetAddress address, int tcpPort) {
        this.peerId = peerId;
        this.address = address;
        this.tcpPort = tcpPort;
        this.lastSeen = System.currentTimeMillis();
    }
}
