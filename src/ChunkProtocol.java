public class ChunkProtocol {
    public static final int CHUNK_SIZE = 256 * 1024;

    // request
    public static final int MSG_CHUNK_REQ  = 1;
    // response
    public static final int MSG_CHUNK_RESP = 2;
    public static final int MSG_ERROR      = 3;
}
