import java.io.*;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ChunkServer {

    private final int port;
    private final CatalogService catalog;
    private ServerSocket serverSocket;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);

    public ChunkServer(int port, CatalogService catalog) {
        this.port = port;
        this.catalog = catalog;
    }

    public void start() throws Exception {
        serverSocket = new ServerSocket(port);
        System.out.println("ChunkServer listening on TCP port " + port);

        new Thread(() -> {
            while (true) {
                try {
                    Socket s = serverSocket.accept();
                    pool.submit(() -> handleClient(s));
                } catch (Exception e) {
                    System.out.println("ChunkServer accept error: " + e.getMessage());
                }
            }
        }, "tcp-chunk-accept").start();
    }

    private void handleClient(Socket s) {
        try (Socket socket = s;
             DataInputStream in = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {

            while (true) {
                int msgType;
                try {
                    msgType = in.readInt();
                } catch (EOFException eof) {
                    return;
                }

                if (msgType == ChunkProtocol.MSG_CHUNK_REQ) {
                    String videoId = in.readUTF();
                    int chunkNo = in.readInt();

                    File file = catalog.findFileByVideoId(videoId);
                    if (file == null) {
                        out.writeInt(ChunkProtocol.MSG_ERROR);
                        out.writeUTF("NOT_FOUND");
                        out.flush();
                        continue;
                    }

                    long offset = (long) chunkNo * ChunkProtocol.CHUNK_SIZE;
                    if (offset >= file.length()) {
                        out.writeInt(ChunkProtocol.MSG_ERROR);
                        out.writeUTF("OUT_OF_RANGE");
                        out.flush();
                        continue;
                    }

                    int len = (int) Math.min(ChunkProtocol.CHUNK_SIZE, file.length() - offset);
                    byte[] buf = new byte[len];

                    try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
                        raf.seek(offset);
                        raf.readFully(buf);
                    }

                    out.writeInt(ChunkProtocol.MSG_CHUNK_RESP);
                    out.writeUTF(videoId);
                    out.writeInt(chunkNo);
                    out.writeInt(len);
                    out.write(buf);
                    out.flush();
                }
            }

        } catch (Exception e) {
            // client disconnect vs
        }
    }
}
