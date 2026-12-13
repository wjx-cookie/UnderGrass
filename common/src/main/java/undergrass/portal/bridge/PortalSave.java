package undergrass.portal.bridge;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;
import undergrass.portal.PortalEnd;
import undergrass.portal.PortalPair;
import undergrass.portal.PortalState;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Properties;

/**
 * 绑定关系与每门历史快照都随世界存档落盘（存到世界根目录下自己的文件），
 * 不占用方块的 BLOCK_ENTITY_DATA，也不塞进任何平台的能力系统。
 * 用 properties + Base64 是刻意的：只依赖 JDK，重启零残留的不是门数据，
 * 而是光照链路的虚拟光表——那份仍由 tick 重建。
 */
public final class PortalSave {
    private static final String FILE_NAME = "undergrass_portals.properties";
    private static final String PREFIX_PAIR = "pair.";
    private static final String PREFIX_SNAPSHOT = "snap.";
    private static final String PREFIX_TIME = "time.";

    private PortalSave() {
    }

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve(FILE_NAME);
    }

    public static List<PortalPair> load(MinecraftServer server) {
        List<PortalPair> out = new ArrayList<>();
        Path path = file(server);
        if (!Files.exists(path)) {
            return out;
        }
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(path)) {
            p.load(in);
        } catch (IOException e) {
            return out;
        }
        for (int i = 0; ; i++) {
            String a = p.getProperty(PREFIX_PAIR + i + ".a");
            String b = p.getProperty(PREFIX_PAIR + i + ".b");
            if (a == null || b == null) {
                break;
            }
            PortalEnd endA = PortalEnd.parse(a);
            PortalEnd endB = PortalEnd.parse(b);
            if (endA == null || endB == null) {
                continue;
            }
            PortalPair pair = new PortalPair(endA, endB);
            put(pair, endA, p.getProperty(PREFIX_SNAPSHOT + a), p.getProperty(PREFIX_TIME + a));
            put(pair, endB, p.getProperty(PREFIX_SNAPSHOT + b), p.getProperty(PREFIX_TIME + b));
            out.add(pair);
        }
        return out;
    }

    private static void put(PortalPair pair, PortalEnd end, String snap, String time) {
        if (snap == null || snap.isEmpty()) {
            return;
        }
        try {
            long t = time == null ? 0L : Long.parseLong(time);
            pair.putSnapshot(end, Base64.getDecoder().decode(snap), t);
        } catch (IllegalArgumentException ignored) {
            // 坏快照直接丢弃，回退到木板墙，不影响绑定。
        }
    }

    public static void save(MinecraftServer server, PortalState state) {
        Properties p = new Properties();
        int i = 0;
        for (PortalPair pair : state.pairs()) {
            String ka = pair.a().key();
            String kb = pair.b().key();
            p.setProperty(PREFIX_PAIR + i + ".a", ka);
            p.setProperty(PREFIX_PAIR + i + ".b", kb);
            write(p, ka, pair.snapshot(pair.a()), pair.snapshotTime(pair.a()));
            write(p, kb, pair.snapshot(pair.b()), pair.snapshotTime(pair.b()));
            i++;
        }
        Path path = file(server);
        try {
            Files.createDirectories(path.getParent());
            try (OutputStream out = Files.newOutputStream(path)) {
                p.store(out, "UnderGrass portal bindings and per-door snapshots");
            }
        } catch (IOException ignored) {
            // 写盘失败只影响持久化，不影响本次会话的玩法。
        }
    }

    private static void write(Properties p, String key, byte[] bytes, long time) {
        if (bytes.length == 0) {
            return;
        }
        p.setProperty(PREFIX_SNAPSHOT + key, Base64.getEncoder().encodeToString(bytes));
        p.setProperty(PREFIX_TIME + key, Long.toString(time));
    }
}
