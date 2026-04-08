import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.io.File;
import java.net.InetAddress;
import java.net.Socket;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class GuiApp {

    private final PeerRegistry registry;
    private final DiscoveryService discovery;
    private CatalogService catalog;

    private JFrame f;
    private VlcPlayerPanel vlcPlayerPanel;

    // UI state
    private volatile boolean connected = false;
    private File rootVideoFolder = new File(System.getProperty("user.dir"));
    private File bufferFolder = new File(System.getProperty("user.dir"));

    // Left: peers + available videos
    private final DefaultListModel<String> peerListModel = new DefaultListModel<>();
    private final DefaultListModel<String> availableVideosModel = new DefaultListModel<>();
    private final Map<Integer, SearchHit> hitByIndex = new HashMap<>();
    private final Set<String> seenVideoIds = new HashSet<>(); // Track unique videos by videoId

    // Top: status
    private final JLabel statusLabel = new JLabel("Status: DISCONNECTED");
    private final JLabel rootLabel = new JLabel("Root Video Folder: -");
    private final JLabel bufferLabelTop = new JLabel("Buffer Folder: -");

    // Bottom: buffer
    private final JLabel globalBufferLabel = new JLabel("Global Buffer Status: 0.0%");

    // Active streams table
    private DefaultTableModel streamsModel;
    private JTable streamsTable;

    // one current stream tracking (easy). Sonra istersen Map yaparız.
    private volatile StreamBuffer currentBuffer = null;

    // dynamic buffering için
    private long currentDownloadStartMs = 0L;
    private boolean playbackStarted = false;



    public GuiApp(PeerRegistry registry, DiscoveryService discovery) {
        this.registry = registry;
        this.discovery = discovery;
    }
    
    public void setCatalogService(CatalogService catalog) {
        this.catalog = catalog;
    }

    public void show() {
        f = new JFrame("P2P Video Streaming Application");
        f.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        f.setSize(1050, 650);
        f.setLayout(new BorderLayout(8, 8));

        // menu bar
        f.setJMenuBar(buildMenuBar());

        // top status panel
        JPanel top = new JPanel(new GridLayout(1, 3, 8, 8));
        top.add(statusLabel);
        top.add(rootLabel);
        top.add(bufferLabelTop);
        f.add(top, BorderLayout.NORTH);

        // LEFT panel: search + available videos
        JPanel left = new JPanel();
        left.setLayout(new BorderLayout(6, 6));
        left.setPreferredSize(new Dimension(360, 650));

        JPanel searchPanel = new JPanel(new BorderLayout(6, 6));
        JTextField searchField = new JTextField();
        JButton searchBtn = new JButton("Search");
        searchPanel.add(searchField, BorderLayout.CENTER);
        searchPanel.add(searchBtn, BorderLayout.EAST);

        JLabel availLabel = new JLabel("Available Videos on Network");
        JList<String> availableList = new JList<>(availableVideosModel);

        JPanel availPanel = new JPanel(new BorderLayout(6, 6));
        availPanel.add(availLabel, BorderLayout.NORTH);
        availPanel.add(new JScrollPane(availableList), BorderLayout.CENTER);

        left.add(searchPanel, BorderLayout.NORTH);
        left.add(availPanel, BorderLayout.CENTER);

        // RIGHT panel: peers + active streams + video player
        JPanel right = new JPanel();
        right.setLayout(new BorderLayout(6, 6));

// peers list
        JList<String> peerList = new JList<>(peerListModel);
        JPanel peersPanel = new JPanel(new BorderLayout(6, 6));
        peersPanel.add(new JLabel("Peers"), BorderLayout.NORTH);
        peersPanel.add(new JScrollPane(peerList), BorderLayout.CENTER);
        peersPanel.setPreferredSize(new Dimension(260, 220));

// active streams table
        streamsModel = new DefaultTableModel(
                new Object[]{"Video", "Source IP", "Chunk#", "Progress %", "Status"},
                0
        ) {
            @Override public boolean isCellEditable(int row, int col) { return false; }
        };
        streamsTable = new JTable(streamsModel);
        JPanel streamsPanel = new JPanel(new BorderLayout(6, 6));
        streamsPanel.add(new JLabel("Active Streams"), BorderLayout.NORTH);
        streamsPanel.add(new JScrollPane(streamsTable), BorderLayout.CENTER);
        streamsPanel.setPreferredSize(new Dimension(650, 180));

// 🔼 Üst kısım: Peers + Streams
        JPanel topRight = new JPanel(new BorderLayout(6, 6));
        topRight.add(peersPanel, BorderLayout.WEST);
        topRight.add(streamsPanel, BorderLayout.CENTER);

// 🔽 Altta: Video Player (VLC)
        vlcPlayerPanel = new VlcPlayerPanel();
        vlcPlayerPanel.setPreferredSize(new Dimension(400, 220));

        JPanel playerPanel = new JPanel(new BorderLayout());
        playerPanel.setBorder(BorderFactory.createTitledBorder("Video Player"));
        playerPanel.add(vlcPlayerPanel, BorderLayout.CENTER);

// 📍 Birleştiriyoruz
        right.add(topRight, BorderLayout.NORTH);
        right.add(playerPanel, BorderLayout.CENTER);


        // bottom global buffer
        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(globalBufferLabel, BorderLayout.CENTER);

        // center split: left + right
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, left, right);
        split.setDividerLocation(360);
        f.add(split, BorderLayout.CENTER);
        f.add(bottom, BorderLayout.SOUTH);

        // timers
        new javax.swing.Timer(1000, e -> refreshPeers()).start();
        new javax.swing.Timer(300, e -> refreshBufferUI()).start();
        
        // Periodic discovery: send discovery messages every 5 seconds when connected
        new javax.swing.Timer(5000, e -> {
            if (connected) {
                try {
                    discovery.discoverToPorts(Main.OVERLAY_UDP_PORTS, 2);
                } catch (Exception ex) {
                    // Silently ignore discovery errors
                }
            }
        }).start();

        // Search button action
        searchBtn.addActionListener(e -> {
            if (!connected) {
                JOptionPane.showMessageDialog(f, "Not connected. Stream -> Connect first.");
                return;
            }
            String term = searchField.getText().trim();
            if (term.isEmpty()) return;

            clearSearchResults();

            try {
                discovery.sendSearch(term, Main.OVERLAY_UDP_PORTS);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(f, ex.getMessage(), "Search error", JOptionPane.ERROR_MESSAGE);
            }
        });

        // listen for SEARCH_RESP and fill available list
        discovery.setSearchResultListener((fromPeerId, payload) -> {
            SwingUtilities.invokeLater(() -> {
                for (String line : payload.split("\n")) {
                    line = line.trim();
                    if (line.isEmpty()) continue;

                    String[] parts = line.split("\\|");
                    if (parts.length < 3) {
                        continue;
                    }

                    String videoId  = parts[0];
                    String fileName = parts[1];
                    long fileSize;
                    try {
                        fileSize = Long.parseLong(parts[2].trim());
                    } catch (NumberFormatException nfe) {
                        continue;
                    }

                    // Deduplicate: skip if we already have this video (by videoId)
                    if (seenVideoIds.contains(videoId)) {
                        continue;
                    }

                    // registry'den IP/TCP varsa al, yoksa peerId yaz
                    String ip  = fromPeerId;
                    int    tcp = -1;
                    PeerInfo pi = registry.get(fromPeerId);
                    if (pi != null) {
                        ip  = pi.address.getHostAddress();
                        tcp = pi.tcpPort;
                    }

                    // Mark this videoId as seen
                    seenVideoIds.add(videoId);

                    int row = availableVideosModel.size();
                    availableVideosModel.addElement(
                            fileName + " (" + fileSize + " bytes) from " + ip + (tcp > 0 ? (":" + tcp) : "")
                    );
                    hitByIndex.put(row, new SearchHit(videoId, fileName, fileSize, ip, tcp));
                }
            });
        });


        // double click to download (start stream)
        availableList.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) {
                    int idx = availableList.locationToIndex(e.getPoint());
                    SearchHit hit = hitByIndex.get(idx);
                    if (hit != null) startStreamDownload(hit);
                }
            }
        });

        // initial labels
        refreshFolderLabels();

        f.setVisible(true);
    }

    private JMenuBar buildMenuBar() {
        JMenuBar mb = new JMenuBar();

        JMenu stream = new JMenu("Stream");
        JMenuItem connect = new JMenuItem("Connect");
        JMenuItem disconnect = new JMenuItem("Disconnect");
        JMenuItem setRoot = new JMenuItem("Set Root Video Folder");
        JMenuItem setBuffer = new JMenuItem("Set Buffer Folder");
        JMenuItem filters = new JMenuItem("Manage Exclusion Filters");

        connect.addActionListener(e -> doConnect());
        disconnect.addActionListener(e -> doDisconnect());
        setRoot.addActionListener(e -> chooseRootFolder());
        setBuffer.addActionListener(e -> chooseBufferFolder());

        // 🔹 EXCLUSION FILTER DİYALOĞU
        filters.addActionListener(e -> {
            ExclusionFilterConfig.showDialog(f);
            // İstersen burada katalogu yeniden taratabilirsin:
            // catalog.rescan();  (GuiApp'a CatalogService referansı geçirirsek)
        });

        stream.add(connect);
        stream.add(disconnect);
        stream.addSeparator();
        stream.add(setRoot);
        stream.add(setBuffer);
        stream.addSeparator();           // görünür ayrım için
        stream.add(filters);

        JMenu help = new JMenu("Help");
        JMenuItem about = new JMenuItem("About Developer");
        about.addActionListener(e -> JOptionPane.showMessageDialog(
                f,
                "Developer: Efe Basbayram\nCSE471 Term Project\nP2P Video Streaming Application",
                "About",
                JOptionPane.INFORMATION_MESSAGE
        ));
        help.add(about);

        mb.add(stream);
        mb.add(help);
        return mb;
    }


    private void doConnect() {
        if (connected) return;
        try {
            // UDP discovery thread'i başlat
            discovery.start();

            connected = true;
            statusLabel.setText("Status: CONNECTED");

            // İstersen discovery flood'u da atalım (Docker'daki peers yine kendi aralarında keşif yapıyor)
            try {
                discovery.discoverToPorts(Main.OVERLAY_UDP_PORTS, 2);
            } catch (Exception ignore) {}

            // 🔹 Docker senaryosu için: bilinen peer'leri elle registry'ye ekle
            // Host açısından hepsi 127.0.0.1 üzerindeki farklı TCP portları gibi görünüyor.
            // Sadece Docker çalışıyorsa ekle (port kontrolü ile)
            try {
                InetAddress host = InetAddress.getByName("127.0.0.1");
                
                // Docker'ın çalışıp çalışmadığını kontrol et (ilk peer'in portuna bağlanmayı dene)
                if (isDockerRunning(host, 50010)) {
                    // Bunlar docker-compose.yml'deki TCP portları ile aynı olmalı
                    registry.upsert("docker-peera1", host, 50010);
                    registry.upsert("docker-peera2", host, 50011);
                    registry.upsert("docker-peerb1", host, 50020);
                    registry.upsert("docker-peerb2", host, 50021);
                    registry.upsert("docker-bridge", host, 50030);
                }
            } catch (Exception ignore) {}

            refreshPeers();

        } catch (Exception ex) {
            JOptionPane.showMessageDialog(f, ex.getMessage(), "Connect error", JOptionPane.ERROR_MESSAGE);
        }
    }


    private void doDisconnect() {
        if (!connected) return;
        try {
            discovery.stop(); // DiscoveryService içinde bir stop() eklediğini varsayıyorum
            connected = false;
            statusLabel.setText("Status: DISCONNECTED");
            peerListModel.clear();
            clearSearchResults();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(f, ex.getMessage(), "Disconnect error", JOptionPane.ERROR_MESSAGE);
        }
    }

    /**
     * Docker'ın çalışıp çalışmadığını kontrol eder.
     * İlk Docker peer'inin TCP portuna bağlanmayı dener.
     */
    private boolean isDockerRunning(InetAddress host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new java.net.InetSocketAddress(host, port), 500); // 500ms timeout
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void chooseRootFolder() {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setCurrentDirectory(rootVideoFolder);
        int r = fc.showOpenDialog(f);
        if (r == JFileChooser.APPROVE_OPTION) {
            rootVideoFolder = fc.getSelectedFile();
            refreshFolderLabels();
            
            // Rescan catalog with new root folder
            if (catalog != null) {
                catalog.setRootFolder(rootVideoFolder);
                try {
                    catalog.rescan();
                    JOptionPane.showMessageDialog(f, 
                        "Catalog rescanned. Found " + catalog.searchLocal("").size() + " video(s).",
                        "Catalog Updated",
                        JOptionPane.INFORMATION_MESSAGE);
                } catch (Exception e) {
                    JOptionPane.showMessageDialog(f, 
                        "Catalog rescan failed: " + e.getMessage(),
                        "Error",
                        JOptionPane.ERROR_MESSAGE);
                }
            }
        }
    }

    private void chooseBufferFolder() {
        JFileChooser fc = new JFileChooser();
        fc.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        fc.setCurrentDirectory(bufferFolder);
        int r = fc.showOpenDialog(f);
        if (r == JFileChooser.APPROVE_OPTION) {
            bufferFolder = fc.getSelectedFile();
            refreshFolderLabels();
        }
    }


    private void refreshFolderLabels() {
        rootLabel.setText("Root Video Folder: " + rootVideoFolder.getAbsolutePath());
        bufferLabelTop.setText("Buffer Folder: " + bufferFolder.getAbsolutePath());
    }

    private void refreshPeers() {
        if (!connected) return;
        peerListModel.clear();
        List<PeerInfo> peers = registry.alivePeers();
        for (PeerInfo p : peers) {
            peerListModel.addElement(p.peerId + " @ " + p.address.getHostAddress() + ":" + p.tcpPort);
        }
    }

    private void clearSearchResults() {
        availableVideosModel.clear();
        hitByIndex.clear();
        seenVideoIds.clear(); // Clear seen video IDs when starting a new search
    }

    private void refreshBufferUI() {
        if (currentBuffer == null) return;
        globalBufferLabel.setText(String.format("Global Buffer Status: %.1f%%", currentBuffer.bufferPercent()));
    }

    private void startStreamDownload(SearchHit hit) {
        // çıktı dosyası (buffer folder altında)
        String outPath = new File(bufferFolder, hit.fileName).getAbsolutePath();

        currentBuffer = new StreamBuffer(hit.fileSize);
        globalBufferLabel.setText("Global Buffer Status: 0.0%");

        // dynamic buffering için başlangıç zamanı & flag
        currentDownloadStartMs = System.currentTimeMillis();
        playbackStarted = false;

        // VLC player'a bu dosyayı ve toplam boyutu bildir
        vlcPlayerPanel.prepareMedia(outPath, hit.fileSize);

        // tablo satırı
        int row = streamsModel.getRowCount();
        streamsModel.addRow(new Object[]{
                hit.fileName,
                hit.sourceIp + ":" + hit.tcpPort,
                "-",
                "0.0",
                "Buffering"
        });

        // 🔥 2 parametreli callback: (chunkNo, bytesWritten)
        DownloadProgressCallback cb = (chunkNo, bytesWritten) -> {
            currentBuffer.onChunkWritten(bytesWritten);

            long now = System.currentTimeMillis();
            long elapsedMs = now - currentDownloadStartMs;
            double pct = currentBuffer.bufferPercent();

            // Ortalama hız (MB/s)
            double mbDownloaded = currentBuffer.getWrittenBytes() / (1024.0 * 1024.0);
            double mbps = (elapsedMs > 0)
                    ? (mbDownloaded / (elapsedMs / 1000.0))
                    : 0.0;

            // 🔥 DİNAMİK BUFFER STRATEJİSİ:
            // yavaş bağlantıda daha yüksek buffer eşiği, hızlıda daha düşük
            double newThreshold;
            if (mbps < 0.5) {
                // çok yavaş bağlantı → daha fazla buffer (%20)
                newThreshold = 20.0;
            } else if (mbps < 2.0) {
                // orta hız → orta seviye buffer (%10)
                newThreshold = 10.0;
            } else {
                // hızlı bağlantı → düşük buffer eşiği (%5)
                newThreshold = 5.0;
            }
            currentBuffer.setStartThresholdPercent(newThreshold);

            // playback başlatma koşulu
            if (!playbackStarted && currentBuffer.canStartPlayback()) {
                playbackStarted = true;

                SwingUtilities.invokeLater(() -> {
                    streamsModel.setValueAt("Streaming", row, 4);

                    // 🎬 OYNATMATI BAŞLAT
                    try {
                        vlcPlayerPanel.play();
                    } catch (Exception ex) {
                        System.out.println("VLC start error: " + ex.getMessage());
                    }
                });
            }


            double uiPct = pct;
            SwingUtilities.invokeLater(() -> {
                // 🔹 Chunk# kolonunu güncelle
                streamsModel.setValueAt(chunkNo, row, 2);
                // 🔹 Progress %
                streamsModel.setValueAt(String.format("%.1f", uiPct), row, 3);
                // 🔹 Global buffer + threshold + hız
                globalBufferLabel.setText(String.format(
                        "Global Buffer Status: %.1f%% (th=%.1f%%, speed=%.2f MB/s)",
                        uiPct, currentBuffer.getStartThresholdPercent(), mbps
                ));
            });
        };

        new Thread(() -> {
            try {
                // Use dynamically discovered peers instead of hardcoded addresses
                List<PeerInfo> discoveredPeers = registry.alivePeers();
                StringBuilder peersBuilder = new StringBuilder();
                
                if (discoveredPeers.isEmpty()) {
                    // Fallback: if no peers discovered, try the source peer from search result
                    peersBuilder.append(hit.sourceIp).append(":").append(hit.tcpPort);
                } else {
                    // Build peer list from discovered peers
                    for (int i = 0; i < discoveredPeers.size(); i++) {
                        PeerInfo p = discoveredPeers.get(i);
                        if (i > 0) peersBuilder.append(",");
                        peersBuilder.append(p.address.getHostAddress()).append(":").append(p.tcpPort);
                    }
                    // Also include the source peer from search result if not already in list
                    boolean sourceInList = discoveredPeers.stream().anyMatch(
                        p -> p.address.getHostAddress().equals(hit.sourceIp) && p.tcpPort == hit.tcpPort
                    );
                    if (!sourceInList) {
                        peersBuilder.append(",").append(hit.sourceIp).append(":").append(hit.tcpPort);
                    }
                }
                
                String peers = peersBuilder.toString();

                DownloadFileParallelWithCallback.download(
                        hit.videoId, outPath, hit.fileSize, 6, peers, cb
                );

                SwingUtilities.invokeLater(() -> {
                    streamsModel.setValueAt("Completed", row, 4);
                    streamsModel.setValueAt("-", row, 2);
                    streamsModel.setValueAt("100.0", row, 3);
                    globalBufferLabel.setText("Global Buffer Status: 100.0%");
                });

            } catch (Exception ex) {
                SwingUtilities.invokeLater(() ->
                        streamsModel.setValueAt("ERROR: " + ex.getMessage(), row, 4)
                );
            }
        }, "stream-download").start();
    }



    private static class SearchHit {
        String videoId, fileName, sourceIp;
        long fileSize;
        int tcpPort;
        SearchHit(String videoId, String fileName, long fileSize, String sourceIp, int tcpPort) {
            this.videoId = videoId;
            this.fileName = fileName;
            this.fileSize = fileSize;
            this.sourceIp = sourceIp;
            this.tcpPort = tcpPort;
        }
    }
}
