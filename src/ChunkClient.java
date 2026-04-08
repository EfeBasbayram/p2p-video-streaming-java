import java.io.*;
import java.net.Socket;

public class ChunkClient {

    public static byte[] requestChunk(String host, int port, String videoId, int chunkNo) throws Exception {
        try (Socket s = new Socket(host, port);
             DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
             DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()))) {

            out.writeInt(ChunkProtocol.MSG_CHUNK_REQ);
            out.writeUTF(videoId);
            out.writeInt(chunkNo);
            out.flush();

            int respType = in.readInt();
            if (respType == ChunkProtocol.MSG_ERROR) {
                String err = in.readUTF();
                throw new IOException("Server error: " + err);
            }

            if (respType != ChunkProtocol.MSG_CHUNK_RESP) {
                throw new IOException("Bad respType: " + respType);
            }

            String respVideoId = in.readUTF();
            int respChunkNo = in.readInt();
            int len = in.readInt();

            if (!respVideoId.equals(videoId) || respChunkNo != chunkNo) {
                throw new IOException("Mismatched response");
            }

            byte[] data = new byte[len];
            in.readFully(data);
            return data;
        }
    }
}
