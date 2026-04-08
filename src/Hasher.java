import java.io.*;
import java.security.MessageDigest;

public class Hasher {

    public static String sha256File(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");

        try (InputStream in = new BufferedInputStream(new FileInputStream(f))) {
            byte[] buf = new byte[256 * 1024]; // 256KB buffer OK
            int r;
            while ((r = in.read(buf)) != -1) {
                md.update(buf, 0, r);
            }
        }

        byte[] digest = md.digest();
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
