package uz.sentinel.xray;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class EngineProbeTest {
    static class ChunkPacketBlockController { }
    static class Level { public final ChunkPacketBlockController renamed = null; }
    static class ServerLevel extends Level { int other; }
    static class LevelWithoutEngine { int other; }

    @Test void findsTheEngineByTypeInASuperclass() {
        assertEquals("renamed", EngineProbe.engineField(ServerLevel.class).getName());
    }

    @Test void aBuildWithoutTheEngineIsRecognised() {
        assertNull(EngineProbe.engineField(LevelWithoutEngine.class));
    }
}
