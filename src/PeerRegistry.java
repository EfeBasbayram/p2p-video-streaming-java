import java.net.InetAddress;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PeerRegistry {

    private final Map<String, PeerInfo> peers = new ConcurrentHashMap<>();
    private final long expireMs = 30000;

    public void upsert(String peerId, InetAddress addr, int tcpPort) {
        peers.compute(peerId, (k, v) -> {
            if (v == null) return new PeerInfo(peerId, addr, tcpPort);
            v.lastSeen = System.currentTimeMillis();
            return v;
        });
    }

    public List<PeerInfo> alivePeers() {
        long now = System.currentTimeMillis();
        peers.values().removeIf(p -> now - p.lastSeen > expireMs);
        return new ArrayList<>(peers.values());
    }

    public PeerInfo get(String peerId) {
        return peers.get(peerId);
    }

}
