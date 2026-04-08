import java.net.*;
import java.util.concurrent.atomic.AtomicLong;

public class DiscoveryService {

    private final int port;
    private final String peerId;
    private final int tcpPort;
    private final PeerRegistry registry;
    private final SeenCache seen;

    private DatagramSocket socket;

    // Rate limit: saniyede max forward
    private final AtomicLong windowStartMs = new AtomicLong(System.currentTimeMillis());
    private final AtomicLong forwardedInWindow = new AtomicLong(0);
    private static final int MAX_FORWARD_PER_SEC = 10;

    private CatalogService catalog; // null olabilir

    public interface SearchResultListener {
        void onSearchResult(String fromPeerId, String payload);
    }
    private volatile SearchResultListener searchListener;
    public void setSearchResultListener(SearchResultListener l) { this.searchListener = l; }


    public DiscoveryService(int port, String peerId, int tcpPort,
                            PeerRegistry registry, SeenCache seen) {
        this.port = port;
        this.peerId = peerId;
        this.tcpPort = tcpPort;
        this.registry = registry;
        this.seen = seen;
    }

    public void setCatalogService(CatalogService catalog) {
        this.catalog = catalog;
    }

    public void start() throws Exception {
        // Bind to all IPv4 interfaces (0.0.0.0) to receive packets from Docker networks
        // Use InetSocketAddress to explicitly bind to IPv4
        try {
            java.net.InetSocketAddress addr = new java.net.InetSocketAddress(
                java.net.InetAddress.getByName("0.0.0.0"), port);
            socket = new DatagramSocket(addr);
        } catch (Exception e) {
            // Fallback: bind without explicit address
            socket = new DatagramSocket(port);
        }
        socket.setBroadcast(true);
        System.out.println("[" + peerId + "] DiscoveryService started on UDP port " + port);

        new Thread(() -> {
            byte[] buf = new byte[4096];

            while (true) {
                try {

                    // 🔹 STOP için: soket kapalıysa döngüden çık
                    if (socket == null || socket.isClosed()) {
                        break;
                    }

                    DatagramPacket p = new DatagramPacket(buf, buf.length);
                    socket.receive(p);

                    Message m = MessageCodec.decode(p.getData(), p.getLength());

                    // 1) loop prevention FIRST
                    if (!seen.markIfNew(m.messageId)) continue;

                    // 2) ignore self
                    if (m.peerId != null && m.peerId.equals(peerId)) continue;

                    // 3) registry update
                    // If packet is from Docker gateway IP, use 127.0.0.1 instead (Docker ports are mapped to localhost)
                    InetAddress registryAddr = p.getAddress();
                    String packetSourceIp = p.getAddress().getHostAddress();
                    if (packetSourceIp.equals("172.20.0.1") || packetSourceIp.equals("172.21.0.1")) {
                        try {
                            registryAddr = InetAddress.getByName("127.0.0.1");
                        } catch (Exception e) {
                            // Fallback to original address if resolution fails
                        }
                    }
                    registry.upsert(m.peerId, registryAddr, m.tcpPort);

                    // 4) handle message type
                    if (m.type == MsgType.DISCOVER) {

                        // reply to sender (use replyUdpPort from message if available, otherwise use source port)
                        int replyPort = (m.replyUdpPort > 0) ? m.replyUdpPort : p.getPort();
                        sendReply(p.getAddress(), replyPort);

                        // forward with TTL
                        if (m.ttl > 0) {
                            Message fwd = new Message(MsgType.DISCOVER);
                            fwd.peerId = m.peerId;          // origin
                            fwd.tcpPort = m.tcpPort;        // origin
                            fwd.flags = m.flags;
                            fwd.messageId = m.messageId;    // same msgId
                            fwd.ttl = m.ttl - 1;
                            fwd.payload = m.payload;
                            fwd.replyUdpPort = m.replyUdpPort;  // 🔴 EKLENECEK SATIR

                            forwardLimitedToPorts(fwd, Main.OVERLAY_UDP_PORTS);
                        }
                    }

                    else if (m.type == MsgType.SEARCH_REQ) {
                        // forward search with TTL (flood scope)
                        if (m.ttl > 0) {
                            try {
                                Message fwd = new Message(MsgType.SEARCH_REQ);
                                fwd.peerId = m.peerId;
                                fwd.tcpPort = m.tcpPort;
                                fwd.flags = m.flags;
                                fwd.messageId = m.messageId;
                                fwd.ttl = m.ttl - 1;
                                fwd.payload = m.payload; // search term
                                fwd.replyUdpPort = m.replyUdpPort; // Preserve reply port

                                forwardLimitedToPorts(fwd, Main.OVERLAY_UDP_PORTS);
                            } catch (Exception ex) {
                                // Silently ignore forwarding errors
                            }
                        }

                        // local search reply
                        if (catalog != null) {
                            try {
                                String term = MessageCodec.strFrom(m.payload);
                                java.util.List<CatalogItem> results = catalog.searchLocal(term);

                                StringBuilder sb = new StringBuilder();
                                for (CatalogItem it : results) {
                                    sb.append(it.videoId).append("|")
                                            .append(it.fileName).append("|")
                                            .append(it.fileSize).append("\n");
                                }

                                Message resp = new Message(MsgType.SEARCH_RESP);
                                resp.ttl = 0;
                                resp.peerId = peerId;
                                resp.tcpPort = tcpPort;
                                resp.messageId = java.util.UUID.randomUUID();
                                resp.payload = MessageCodec.str(sb.toString());

                                byte[] data = MessageCodec.encode(resp);
                                int replyPort = (m.replyUdpPort > 0) ? m.replyUdpPort : p.getPort();
                                
                                // Docker peer ports: 50000-52000 (subnetA: 50000-50001, subnetB: 51000-51001, bridge: 52000)
                                // If reply port is NOT a Docker peer port, it's likely the host
                                InetAddress replyAddr = p.getAddress();
                                boolean isDockerPeerPort = (replyPort >= 50000 && replyPort <= 52000);
                                boolean isNotDockerPeerPort = !isDockerPeerPort;
                                
                                // If we're in Docker and reply port is NOT a Docker peer port, send to host
                                String sourceIp = p.getAddress().getHostAddress();
                                if (isNotDockerPeerPort && (sourceIp.startsWith("172.20.") || sourceIp.startsWith("172.21."))) {
                                    // Running in Docker, replying to host - try host.docker.internal first, then gateway
                                    try {
                                        replyAddr = InetAddress.getByName("host.docker.internal");
                                    } catch (Exception e1) {
                                        try {
                                            if (sourceIp.startsWith("172.20.")) {
                                                replyAddr = InetAddress.getByName("172.20.0.1"); // subnetA gateway
                                            } else if (sourceIp.startsWith("172.21.")) {
                                                replyAddr = InetAddress.getByName("172.21.0.1"); // subnetB gateway
                                            }
                                        } catch (Exception e2) {
                                            replyAddr = p.getAddress(); // Fallback to original
                                        }
                                    }
                                }
                                
                                socket.send(new DatagramPacket(data, data.length, replyAddr, replyPort));
                            } catch (Exception ex) {
                                // Silently ignore send errors
                            }
                        }
                    }

                    else if (m.type == MsgType.SEARCH_RESP) {
                        String payload = MessageCodec.strFrom(m.payload);
                        if (!payload.isEmpty()) {
                            // Log discovered videos
                            for (String line : payload.split("\n")) {
                                line = line.trim();
                                if (line.isEmpty()) continue;
                                String[] parts = line.split("\\|");
                                if (parts.length >= 2) {
                                    String videoId = parts[0];
                                    String fileName = parts[1];
                                    String peerAddr = p.getAddress().getHostAddress() + ":" + m.tcpPort;
                                    System.out.println("[UdpDiscovery] " + fileName + " @ " + peerAddr);
                                }
                            }
                            
                            if (searchListener != null) {
                                searchListener.onSearchResult(m.peerId, payload);
                            }
                        }
                    }
                    else if (m.type == MsgType.DISCOVER_REPLY) {
                        // Registry already updated above, so peer should be visible
                    }


                } catch (Exception e) {
                    // 🔹 Soket kapatıldıysa bu exception normal, döngüden çık
                    if (socket == null || socket.isClosed()) {
                        break;
                    }
                    // Silently ignore receive errors
                }
            }
        }, "udp-discovery-recv").start();
    }

    // 🔹 DISCONNECT için eklendi
    public void stop() {
        try {
            if (socket != null && !socket.isClosed()) {
                socket.close();
            }
        } catch (Exception ignored) {}
    }

    private void sendReply(InetAddress addr, int targetPort) throws Exception {
        Message r = new Message(MsgType.DISCOVER_REPLY);
        r.peerId = peerId;
        r.tcpPort = tcpPort;
        r.ttl = 0;

        byte[] data = MessageCodec.encode(r);
        socket.send(new DatagramPacket(data, data.length, addr, targetPort));
    }

    public void discoverToPorts(int[] ports, int ttl) throws Exception {
        if (socket == null || socket.isClosed()) {
            return;
        }
        
        Message m = new Message(MsgType.DISCOVER);
        m.ttl = ttl;
        m.peerId = peerId;
        m.tcpPort = tcpPort;
        m.replyUdpPort = this.port; // Tell receivers where to send reply

        byte[] data = MessageCodec.encode(m);

        for (int p : ports) {
            if (p == this.port) continue;

            try {
                // localhost garanti
                socket.send(new DatagramPacket(data, data.length,
                        InetAddress.getByName("127.0.0.1"), p));

                // LAN broadcast
                for (InetAddress b : NetUtil.getBroadcasts()) {
                    socket.send(new DatagramPacket(data, data.length, b, p));
                }
            } catch (Exception ex) {
                // Silently ignore send errors
            }
        }
    }

    public void sendSearch(String term, int[] ports) throws Exception {
        Message m = new Message(MsgType.SEARCH_REQ);
        m.ttl = 2; // küçük tut
        m.peerId = peerId;
        m.tcpPort = tcpPort;
        m.payload = MessageCodec.str(term);
        m.replyUdpPort = this.port; // cevap benim dinlediğim porta gelsin

        byte[] data = MessageCodec.encode(m);

        for (int p : ports) {
            if (p == this.port) continue;

            socket.send(new DatagramPacket(data, data.length,
                    InetAddress.getByName("127.0.0.1"), p));

            for (InetAddress b : NetUtil.getBroadcasts()) {
                socket.send(new DatagramPacket(data, data.length, b, p));
            }
        }
    }

    private void forwardLimitedToPorts(Message m, int[] ports) throws Exception {
        if (socket == null || socket.isClosed()) {
            return; // Socket closed, can't forward
        }
        
        long now = System.currentTimeMillis();
        long ws = windowStartMs.get();
        if (now - ws >= 1000) {
            windowStartMs.set(now);
            forwardedInWindow.set(0);
        }

        long count = forwardedInWindow.incrementAndGet();
        if (count > MAX_FORWARD_PER_SEC) return;

        byte[] data = MessageCodec.encode(m);

        for (int p : ports) {
            if (p == this.port) continue;

            try {
                socket.send(new DatagramPacket(data, data.length,
                        InetAddress.getByName("127.0.0.1"), p));

                for (InetAddress b : NetUtil.getBroadcasts()) {
                    socket.send(new DatagramPacket(data, data.length, b, p));
                }
            } catch (Exception ex) {
                // Silently ignore forwarding errors
            }
        }
    }
}
