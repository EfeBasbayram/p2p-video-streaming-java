import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class SeenCache {

    private final Map<UUID, Long> seen = new ConcurrentHashMap<>();
    private final long ttl = 60000;

    public boolean markIfNew(UUID id) {
        long now = System.currentTimeMillis();
        seen.entrySet().removeIf(e -> now - e.getValue() > ttl);
        return seen.putIfAbsent(id, now) == null;
    }
}
