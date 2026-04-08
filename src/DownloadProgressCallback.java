public interface DownloadProgressCallback {
    void onChunkDownloaded(int chunkNo, int bytes);
}
