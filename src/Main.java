import javax.swing.SwingUtilities;
import java.io.File;
import java.util.UUID;

public class Main {

    // 🔹 Docker overlay UDP portları (docker-compose.yml ile uyumlu)
    // peera1: 50000, peera2: 50001, peerb1: 51000, peerb2: 51001, bridgepeer: 52000
    // Also includes alternative ports (60000+) for local testing when Docker ports are in use
    static final int[] OVERLAY_UDP_PORTS = {
            60000, 60001,   // Alternative ports for local testing
            50000, 50001,   // subnetA (Docker)
            51000, 51001,   // subnetB (Docker)
            52000           // bridgePeer (Docker)
    };

    public static void main(String[] args) throws Exception {
        // GUI için local (host) portları:
        int myUdpPort = (args.length >= 1) ? Integer.parseInt(args[0]) : 53000;
        int myTcpPort = (args.length >= 2) ? Integer.parseInt(args[1]) : 50040;

        String peerId = "peer-" + UUID.randomUUID().toString().substring(0, 6);

        PeerRegistry registry = new PeerRegistry();
        SeenCache seen = new SeenCache();

        // 🔹 Windows'taki kendi paylaşım klasörün (GUI tarafı)
        CatalogService catalog = new CatalogService();
        catalog.setRootFolder(new File("C:\\Users\\fener\\Desktop\\Project\\source"));
        try {
            catalog.rescan();
            System.out.println("Catalog loaded. Local matches for '': " + catalog.searchLocal("").size());
        } catch (Exception e) {
            System.out.println("Catalog scan failed: " + e.getMessage());
        }

        // 🔹 Discovery + Catalog bağla
        DiscoveryService discovery = new DiscoveryService(myUdpPort, peerId, myTcpPort, registry, seen);
        discovery.setCatalogService(catalog);

        // 🔹 Chunk server (GUI peer'i de dosya servisi verebiliyor)
        ChunkServer chunkServer = new ChunkServer(myTcpPort, catalog);
        chunkServer.start();
        System.out.println("ChunkServer listening on TCP port " + myTcpPort);

        // 🔹 GUI
        GuiApp gui = new GuiApp(registry, discovery);
        gui.setCatalogService(catalog); // Pass catalog service for folder rescan
        SwingUtilities.invokeLater(gui::show);
    }
}
