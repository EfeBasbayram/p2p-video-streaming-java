import java.io.File;
import java.util.UUID;

public class HeadlessMain {

    // Docker overlay UDP portları (docker-compose.yml ile uyumlu)
    // peera1: 50000, peera2: 50001, peerb1: 51000, peerb2: 51001, bridgepeer: 52000
    // Also includes GUI port (53000) and alternative test ports (60000+)
    static final int[] OVERLAY_UDP_PORTS = {
            50000, 50001,   // subnetA (Docker)
            51000, 51001,   // subnetB (Docker)
            52000,          // bridgePeer (Docker)
            53000,          // GUI default port
            60000, 60001    // Alternative test ports
    };

    public static void main(String[] args) throws Exception {
        if (args.length < 3) {
            System.out.println("Usage: HeadlessMain <udpPort> <tcpPort> <rootFolder>");
            return;
        }

        int myUdpPort = Integer.parseInt(args[0]);
        int myTcpPort = Integer.parseInt(args[1]);
        File rootFolder = new File(args[2]);

        String peerId = "peer-" + UUID.randomUUID().toString().substring(0, 6);
        System.out.println("[" + peerId + "] starting HEADLESS peer (UDP=" + myUdpPort +
                ", TCP=" + myTcpPort + ", ROOT=" + rootFolder.getAbsolutePath() + ")");

        PeerRegistry registry = new PeerRegistry();
        SeenCache seen = new SeenCache();

        // ---- Catalog ----
        CatalogService catalog = new CatalogService();
        catalog.setRootFolder(rootFolder);
        try {
            catalog.rescan();
            System.out.println("[" + peerId + "] Catalog loaded. Local matches for '': "
                    + catalog.searchLocal("").size());
        } catch (Exception e) {
            System.out.println("[" + peerId + "] Catalog scan failed: " + e.getMessage());
        }

        // ---- Discovery ----
        DiscoveryService discovery = new DiscoveryService(myUdpPort, peerId, myTcpPort, registry, seen);
        discovery.setCatalogService(catalog);   // 🔴 SEARCH_REQ -> searchLocal(...) için şart!
        discovery.start();                      // 🔴 UDP dinleyiciyi başlat

        // ---- Chunk Server ----
        ChunkServer chunkServer = new ChunkServer(myTcpPort, catalog);
        chunkServer.start();
        System.out.println("[" + peerId + "] ChunkServer listening on TCP port " + myTcpPort);

        long lastHello = 0;

        // ---- Basit sonsuz döngü: ara ara discover + peer listesi ----
        while (true) {
            long now = System.currentTimeMillis();
            if (now - lastHello > 5000) {
                try {
                    discovery.discoverToPorts(OVERLAY_UDP_PORTS, 1);
                } catch (Exception e) {
                    // Silently ignore discovery errors
                }
                lastHello = now;
            }

            Thread.sleep(5000);
        }
    }
}
