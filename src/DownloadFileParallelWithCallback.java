import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.ConcurrentHashMap;

public class DownloadFileParallelWithCallback {

    public static void download(String videoId, String outPath, long fileSize, int threads, String peersArg,
                                DownloadProgressCallback cb) throws Exception {

        List<PeerEndpoint> peers = parsePeers(peersArg);
        int totalChunks = (int) Math.ceil(fileSize / (double) ChunkProtocol.CHUNK_SIZE);

        // Extract filename from path for logging
        String fileName = new File(outPath).getName();
        System.out.println("[Headless] Starting download: " + fileName + " chunks=" + totalChunks);

        File outFile = new File(outPath);

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        AtomicInteger done = new AtomicInteger(0);
        
        // Track written chunks to detect duplicates
        Set<Integer> writtenChunks = ConcurrentHashMap.newKeySet();

        long totalStart = System.currentTimeMillis();  // 🔹 toplam süre başlangıcı

        try (RandomAccessFile raf = new RandomAccessFile(outFile, "rw")) {
            raf.setLength(fileSize);

            List<Future<?>> futures = new ArrayList<>();
            
            // Retry mechanism: failed chunks will be retried
            final int MAX_RETRIES = 3;
            final long RETRY_DELAY_MS = 1000; // 1 second delay between retries

            for (int chunkNo = 0; chunkNo < totalChunks; chunkNo++) {
                final int c = chunkNo;

                futures.add(pool.submit(() -> {
                    int idx = c % peers.size();
                    byte[] data = null;
                    Exception lastErr = null;
                    
                    // Retry loop with exponential backoff
                    for (int retry = 0; retry < MAX_RETRIES; retry++) {
                        // Try all peers for this chunk
                        for (int attempt = 0; attempt < peers.size(); attempt++) {
                            PeerEndpoint ep = peers.get((idx + attempt) % peers.size());
                            try {
                                long t0 = System.currentTimeMillis();
                                data = ChunkClient.requestChunk(ep.host, ep.port, videoId, c);
                                long t1 = System.currentTimeMillis();

                                // Log chunk received
                                System.out.println("[TcpChunkClient] Received chunk " + c + " (" + data.length + " bytes) from " + ep.host + ":" + ep.port);
                                
                                // Log multi-source
                                System.out.println("[MultiSource] chunk=" + c + " from " + ep.host + ":" + ep.port);

                                break;
                            } catch (Exception e) {
                                lastErr = e;
                            }
                        }
                        
                        if (data != null) break; // Success, exit retry loop
                        
                        // Wait before retry (exponential backoff)
                        if (retry < MAX_RETRIES - 1) {
                            try {
                                Thread.sleep(RETRY_DELAY_MS * (retry + 1));
                            } catch (InterruptedException ie) {
                                Thread.currentThread().interrupt();
                                break;
                            }
                        }
                    }
                    
                    if (data == null) {
                        throw new RuntimeException("Chunk " + c + " failed after " + MAX_RETRIES + " retries: " + lastErr);
                    }

                    long offset = (long) c * ChunkProtocol.CHUNK_SIZE;
                    synchronized (raf) {
                        // Check if chunk already written (duplicate detection)
                        if (writtenChunks.contains(c)) {
                            if (cb != null) cb.onChunkDownloaded(c, data.length);
                            return null;
                        }
                        
                        raf.seek(offset);
                        raf.write(data);
                        writtenChunks.add(c); // Mark chunk as written
                    }

                    if (cb != null) cb.onChunkDownloaded(c, data.length);
                    
                    // Log progress
                    int currentProgress = done.incrementAndGet();
                    System.out.println("[Headless] progress=" + currentProgress + "/" + totalChunks);

                    return null;
                }));
            }

            for (Future<?> f : futures) f.get();
            
            // Log file saved
            System.out.println("[Headless] Saved to: " + outFile.getAbsolutePath());
        } finally {
            pool.shutdownNow();
            long totalEnd = System.currentTimeMillis();     // 🔹 toplam süre sonu
            double totalSec = (totalEnd - totalStart) / 1000.0;
            double mb = fileSize / (1024.0 * 1024.0);

            System.out.printf(
                    "%n[STATS] Downloaded %d chunks (%.2f MB) in %.3f seconds%n",
                    totalChunks, mb, totalSec
            );
        }
    }

    private static List<PeerEndpoint> parsePeers(String peersArg) {
        List<PeerEndpoint> peers = new ArrayList<>();
        for (String part : peersArg.split(",")) {
            part = part.trim();
            if (part.isEmpty()) continue;
            String[] hp = part.split(":");
            peers.add(new PeerEndpoint(hp[0], Integer.parseInt(hp[1])));
        }
        return peers;
    }
}
