import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;

public class ExclusionFilterConfig {

    private static final List<String> patterns = new ArrayList<>();

    public static boolean isExcluded(String fileNameOrPath) {
        for(String p : patterns) {
            if(fileNameOrPath.toLowerCase().contains(p.toLowerCase()))
                return true;
        }
        return false;
    }

    public static void showDialog(JFrame parent) {
        JTextArea area = new JTextArea(10,40);
        StringBuilder sb = new StringBuilder();
        for(String p : patterns) sb.append(p).append("\n");
        area.setText(sb.toString());

        int r = JOptionPane.showConfirmDialog(parent, new JScrollPane(area),
                "Exclusion Filters (one per line)\ne.g. .tmp, cache, secret, x.mp4",
                JOptionPane.OK_CANCEL_OPTION);

        if (r == JOptionPane.OK_OPTION) {
            patterns.clear();
            for(String l : area.getText().split("\n")) {
                l = l.trim();
                if(!l.isEmpty()) patterns.add(l);
            }
            JOptionPane.showMessageDialog(parent, "Filters updated.");
        }
    }

    public static List<String> getPatterns() {
        return patterns;
    }
}
