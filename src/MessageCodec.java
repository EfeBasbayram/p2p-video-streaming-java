import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.nio.charset.StandardCharsets;

public class MessageCodec {

    public static byte[] encode(Message m) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bos);

        out.writeByte(m.version);
        out.writeByte(m.type.code);
        out.writeByte(m.flags);
        out.writeByte(m.ttl);

        out.writeLong(m.messageId.getMostSignificantBits());
        out.writeLong(m.messageId.getLeastSignificantBits());

        out.writeShort(m.tcpPort);
        out.writeShort(m.replyUdpPort);


        byte[] peerBytes = m.peerId.getBytes(StandardCharsets.UTF_8);
        out.writeShort(peerBytes.length);
        out.write(peerBytes);

        if (m.payload == null) {
            out.writeInt(0);
        } else {
            out.writeInt(m.payload.length);
            out.write(m.payload);
        }

        return bos.toByteArray();
    }

    public static Message decode(byte[] data, int len) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data, 0, len));

        int version = in.readUnsignedByte();
        MsgType type = MsgType.fromCode(in.readUnsignedByte());
        byte flags = in.readByte();
        int ttl = in.readUnsignedByte();

        long msb = in.readLong();
        long lsb = in.readLong();
        UUID msgId = new UUID(msb, lsb);

        int tcpPort = in.readUnsignedShort();

        int replyUdpPort = in.readUnsignedShort();


        int peerLen = in.readUnsignedShort();
        byte[] peerBytes = new byte[peerLen];
        in.readFully(peerBytes);
        String peerId = new String(peerBytes, StandardCharsets.UTF_8);

        int payloadLen = in.readInt();
        byte[] payload = null;
        if (payloadLen > 0) {
            payload = new byte[payloadLen];
            in.readFully(payload);
        }

        Message m = new Message(type);
        m.version = (byte) version;
        m.flags = flags;
        m.ttl = ttl;
        m.messageId = msgId;
        m.tcpPort = tcpPort;
        m.replyUdpPort = replyUdpPort; // IMPORTANT: Set replyUdpPort from decoded data
        m.peerId = peerId;
        m.payload = payload;

        return m;
    }

    public static byte[] str(String s) {
        return (s == null) ? new byte[0] : s.getBytes(StandardCharsets.UTF_8);
    }

    public static String strFrom(byte[] b) {
        if (b == null || b.length == 0) return "";
        return new String(b, StandardCharsets.UTF_8);
    }

}
