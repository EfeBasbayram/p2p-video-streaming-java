import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class CatalogService {

    private File rootFolder; // paylaşılacak klasör
    private final Map<String, CatalogItem> byVideoId = new ConcurrentHashMap<>();
    private final java.util.Map<String, File> fileById = new java.util.concurrent.ConcurrentHashMap<>();

    public void setRootFolder(File folder) {
        this.rootFolder = folder;
    }

    public void rescan() throws Exception {
        byVideoId.clear();
        fileById.clear();

        if (rootFolder == null || !rootFolder.exists()) return;

        List<File> files = new ArrayList<>();
        collectFiles(rootFolder, files);

        for (File f : files) {
            if (!f.isFile()) continue;

            // 🔹 EXCLUSION FILTER: dosya ismi veya path filtreye takılıyorsa atla
            if (ExclusionFilterConfig.isExcluded(f.getName()) ||
                    ExclusionFilterConfig.isExcluded(f.getAbsolutePath())) {
                continue;
            }

            // uzantı filtresi (sadece video dosyaları)
            String nameLower = f.getName().toLowerCase();
            if (!(nameLower.endsWith(".mp4") ||
                    nameLower.endsWith(".mkv") ||
                    nameLower.endsWith(".avi"))) {
                continue;
            }

            String id = Hasher.sha256File(f);
            byVideoId.put(id, new CatalogItem(id, f.getName(), f.length()));
            fileById.put(id, f);
        }
    }

    public List<CatalogItem> searchLocal(String term) {
        List<CatalogItem> res = new ArrayList<>();
        if (term == null || term.trim().isEmpty()) {
            // Empty search term: return all videos
            for (CatalogItem it : byVideoId.values()) {
                res.add(it);
            }
            return res;
        }
        
        // Filter by search term (case-insensitive filename matching)
        String searchTerm = term.trim().toLowerCase();
        for (CatalogItem it : byVideoId.values()) {
            if (it.fileName.toLowerCase().contains(searchTerm)) {
                res.add(it);
            }
        }
        return res;
    }


    private void collectFiles(File dir, List<File> out) {
        // 🔹 EXCLUSION FILTER: klasör adı veya path filtreye takılıyorsa komple atla
        if (ExclusionFilterConfig.isExcluded(dir.getName()) ||
                ExclusionFilterConfig.isExcluded(dir.getAbsolutePath())) {
            return;
        }

        File[] kids = dir.listFiles();
        if (kids == null) return;

        for (File f : kids) {
            if (f.isDirectory()) {
                collectFiles(f, out);
            } else {
                out.add(f);
            }
        }
    }

    public File findFileByVideoId(String videoId) {
        return fileById.get(videoId);
    }

}
