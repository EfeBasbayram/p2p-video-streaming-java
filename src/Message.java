import java.util.UUID;

public class Message {
    public byte version = 1;
    public MsgType type;
    public byte flags = 0;
    public int ttl;
    public UUID messageId;
    public int tcpPort;
    public String peerId;
    public byte[] payload;
    public int replyUdpPort; // SEARCH reply nereye gelsin


    public Message(MsgType type) {
        this.type = type;
        this.messageId = UUID.randomUUID();
    }
}
