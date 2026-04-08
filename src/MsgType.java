public enum MsgType {
    DISCOVER(1),
    DISCOVER_REPLY(2),
    SEARCH_REQ(3),
    SEARCH_RESP(4),
    CHUNK_REQ(5),
    CHUNK_RESP(6);

    public final int code;

    MsgType(int code) {
        this.code = code;
    }

    public static MsgType fromCode(int code) {
        for (MsgType t : values())
            if (t.code == code) return t;
        throw new IllegalArgumentException("Unknown MsgType: " + code);
    }
}
