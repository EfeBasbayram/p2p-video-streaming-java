import java.net.*;
import java.util.*;

public class NetUtil {

    public static List<InetAddress> getBroadcasts() {
        List<InetAddress> list = new ArrayList<>();
        try {
            Enumeration<NetworkInterface> en = NetworkInterface.getNetworkInterfaces();
            while (en.hasMoreElements()) {
                NetworkInterface ni = en.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                for (InterfaceAddress ia : ni.getInterfaceAddresses()) {
                    if (ia.getBroadcast() != null)
                        list.add(ia.getBroadcast());
                }
            }
        } catch (Exception ignored) {}
        try { list.add(InetAddress.getByName("255.255.255.255")); } catch (Exception ignored) {}
        return list;
    }
}
