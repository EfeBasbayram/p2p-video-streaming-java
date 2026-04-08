import java.util.concurrent.atomic.AtomicLong;

public class StreamBuffer {

    private final long totalSize;
    private final AtomicLong writtenBytes = new AtomicLong(0);

    // 🔹 Başlangıçta sabit, sonra dinamik değişecek
    private volatile double startThresholdPercent = 5.0; // %5 buffer ile başlamayı dene

    public StreamBuffer(long totalSize) {
        this.totalSize = totalSize;
    }

    public void onChunkWritten(int bytes) {
        writtenBytes.addAndGet(bytes);
    }

    public double bufferPercent() {
        if (totalSize <= 0) return 0.0;
        return (writtenBytes.get() * 100.0) / totalSize;
    }

    public long getWrittenBytes() {
        return writtenBytes.get();
    }

    public void setStartThresholdPercent(double p) {
        this.startThresholdPercent = p;
    }

    public double getStartThresholdPercent() {
        return startThresholdPercent;
    }

    public boolean canStartPlayback() {
        return bufferPercent() >= startThresholdPercent;
    }
}
