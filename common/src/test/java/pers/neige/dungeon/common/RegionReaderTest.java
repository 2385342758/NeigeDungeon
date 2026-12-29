package pers.neige.dungeon.common;

import java.io.RandomAccessFile;
import java.io.IOException;
import java.nio.file.Path;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class RegionReaderTest {
    @Test void crossRegion(@TempDir @NonNull Path dir) throws IOException {
        val area = new Area(-1, -1, 0, 0);
        for (int x = -1; x <= 0; x++) for (int z = -1; z <= 0; z++) {
            try (val file = new RandomAccessFile(dir.resolve(Area.file(x, z)).toFile(), "rw")) {
                file.setLength(12288);
                file.seek(4L * ((x & 31) + 32 * (z & 31)));
                file.writeInt(0x201);
                file.seek(8192);
                file.writeInt(2);
                file.writeByte(3);
                file.writeByte(x + 2 * z);
            }
        }
        val found = new java.util.HashSet<Long>();
        RegionReader.visit(dir, area, (x, z, data) -> {
            assertEquals(x + 2 * z, data[0]);
            assertTrue(found.add(Area.key(x, z)));
        });
        assertEquals(area.count(), found.size());
        assertThrows(IOException.class, () -> RegionReader.visit(dir, new Area(0, 0, 1, 0), (x, z, data) -> {}));
    }

    @Test void bounds() {
        assertThrows(IllegalArgumentException.class, () -> new Area(2, 0, 0, 0));
        assertThrows(IllegalArgumentException.class, () -> new Area(Integer.MIN_VALUE, 0, Integer.MAX_VALUE, 0));
        assertThrows(IllegalArgumentException.class, () -> new Area(0, 0, 32, 32));
    }
}
