public class CatalogItem {
    public String videoId;   // SHA-256 hex
    public String fileName;
    public long fileSize;

    public CatalogItem(String videoId, String fileName, long fileSize) {
        this.videoId = videoId;
        this.fileName = fileName;
        this.fileSize = fileSize;
    }
}
