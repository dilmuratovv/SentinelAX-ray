package uz.sentinel.xray.los;

import uz.sentinel.common.nms.Reflect;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

/** What the network thread needs about one player, written by the main thread; positions grouped by chunk. */
final class OreView {
    final UUID id;
    volatile UUID world;
    volatile int minY;
    volatile boolean bypass;
    final Map<Long, Set<Long>> hidden = new ConcurrentHashMap<>();
    final Map<Long, Set<Long>> revealed = new ConcurrentHashMap<>();
    /**
     * Hidden ores with every face against an opaque block: nothing can see them until a block next to them changes,
     * so scans skip them. The network thread unseals them on a block change next to them or a chunk next to theirs.
     */
    final Map<Long, Set<Long>> sealed = new ConcurrentHashMap<>();
    /** Positions the main thread hides again with its own stand-in block change (not "the ore is gone"). */
    final Set<Long> standIns = ConcurrentHashMap.newKeySet();
    final ConcurrentLinkedQueue<long[]> fresh = new ConcurrentLinkedQueue<>();
    final ConcurrentLinkedQueue<long[]> resend = new ConcurrentLinkedQueue<>();
    /** When each revealed ore was last in sight; dropped with its chunk. */
    final Map<Long, Long> lastSeen = new ConcurrentHashMap<>();

    /** Main thread only: where the last scan of hidden / revealed ores stopped. */
    int scanCursor, rehideCursor;
    /** Main thread only: the chunk the player was in at the last scan (a new one starts the scan nearest again). */
    long scanChunk = Long.MIN_VALUE;

    OreView(UUID id) { this.id = id; }

    /**
     * Hidden blocks that are not sealed: the only ones a scan has to look at. Kept in step with {@link #hidden} and
     * {@link #sealed} under this object's lock (the network thread hides and unseals, the main thread seals).
     */
    final Map<Long, Set<Long>> open = new ConcurrentHashMap<>();

    static long chunkOf(long key) { return Reflect.chunkKey(Reflect.keyX(key) >> 4, Reflect.keyZ(key) >> 4); }

    boolean isHidden(long key) {
        Set<Long> s = hidden.get(chunkOf(key));
        return s != null && s.contains(key);
    }

    boolean isRevealed(long key) {
        Set<Long> s = revealed.get(chunkOf(key));
        return s != null && s.contains(key);
    }

    private static void add(Map<Long, Set<Long>> m, long key) {
        m.computeIfAbsent(chunkOf(key), k -> ConcurrentHashMap.newKeySet()).add(key);
    }

    private static boolean remove(Map<Long, Set<Long>> m, long key) {
        Set<Long> s = m.get(chunkOf(key));
        return s != null && s.remove(key);
    }

    synchronized void hide(long key) {
        add(hidden, key);
        if (remove(revealed, key)) lastSeen.remove(key);
        remove(sealed, key);
        add(open, key);
    }

    synchronized void unhide(long key) {
        remove(hidden, key);
        remove(open, key);
        remove(sealed, key);
    }

    synchronized void markRevealed(long key) {
        unhide(key);
        add(revealed, key);
    }

    boolean isSealed(long key) {
        Set<Long> s = sealed.get(chunkOf(key));
        return s != null && s.contains(key);
    }

    /** Every face of this hidden block is covered: scans skip it until a block next to it changes. */
    synchronized void seal(long key) {
        if (!isHidden(key)) return;
        add(sealed, key);
        remove(open, key);
    }

    /** A block changed at {@code key}: it and its six neighbours may be in sight again. */
    void unsealAround(long key) {
        if (sealed.isEmpty()) return;
        int x = Reflect.keyX(key), y = Reflect.keyY(key), z = Reflect.keyZ(key);
        synchronized (this) {
            unseal(key);
            unseal(Reflect.key(x - 1, y, z)); unseal(Reflect.key(x + 1, y, z));
            unseal(Reflect.key(x, y - 1, z)); unseal(Reflect.key(x, y + 1, z));
            unseal(Reflect.key(x, y, z - 1)); unseal(Reflect.key(x, y, z + 1));
        }
    }

    private void unseal(long key) {
        if (remove(sealed, key) && isHidden(key)) add(open, key);
    }

    /** A chunk was (re)sent: what is sealed in it and along the edges of the chunks around it is judged again. */
    synchronized void dropChunk(long chunk) {
        Set<Long> shown = revealed.remove(chunk);
        if (shown != null) lastSeen.keySet().removeAll(shown);
        hidden.remove(chunk); sealed.remove(chunk); open.remove(chunk);
        if (sealed.isEmpty()) return;
        int cx = (int) (chunk >> 32), cz = (int) chunk;
        // only the blocks of the neighbouring chunks that touch this one can have changed neighbours
        unsealEdge(Reflect.chunkKey(cx - 1, cz), 0, 15);  // west neighbour: its east column (x = 15)
        unsealEdge(Reflect.chunkKey(cx + 1, cz), 0, 0);   // east neighbour: its west column (x = 0)
        unsealEdge(Reflect.chunkKey(cx, cz - 1), 1, 15);  // north neighbour: its south row (z = 15)
        unsealEdge(Reflect.chunkKey(cx, cz + 1), 1, 0);   // south neighbour: its north row (z = 0)
    }

    private void unsealEdge(long chunk, int axis, int local) {
        Set<Long> s = sealed.get(chunk);
        if (s == null) return;
        for (Long k : s.toArray(new Long[0])) {
            if (((axis == 0 ? Reflect.keyX(k) : Reflect.keyZ(k)) & 15) == local) unseal(k);
        }
    }

    synchronized void clear() { scanCursor = 0; rehideCursor = 0; hidden.clear(); revealed.clear(); sealed.clear(); open.clear(); standIns.clear(); fresh.clear(); resend.clear(); lastSeen.clear(); }
}
