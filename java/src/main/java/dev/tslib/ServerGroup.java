package dev.tslib;

/**
 * A server group as the server lists it (immutable snapshot).
 */
public class ServerGroup {
    public final long id;
    public final String name;
    /**
     * Icon id as the server reports it; {@code 0} when the group has none.
     */
    public final long iconId;

    public ServerGroup(long id, String name, long iconId) {
        this.id = id;
        this.name = name;
        this.iconId = iconId;
    }

    @Override
    public String toString() {
        return "ServerGroup{id=" + id + ", name=" + name + "}";
    }
}
