package com.jianghan.fengyun.core;

import com.jianghan.fengyun.sim.campaign.Campaign;
import com.jianghan.fengyun.sim.campaign.CampaignSave;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** 历史存档文件（设计书第 42 节）：放在用户目录 `.jianghan-fengyun/saves/`。 */
public final class SaveStore {

    public record Entry(Path file, CampaignSave.Meta meta) {
    }

    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmssSSS");
    private static final DateTimeFormatter SHOW = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final Path dir;

    public SaveStore() {
        this(Path.of(System.getProperty("user.home", "."), ".jianghan-fengyun", "saves"));
    }

    SaveStore(Path dir) {
        this.dir = dir;
    }

    public Path dir() {
        return dir;
    }

    public List<Entry> list() {
        List<Entry> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) {
            return out;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            stream.filter(p -> p.getFileName().toString().endsWith(".jhsave")).forEach(p -> {
                try {
                    String text = Files.readString(p, StandardCharsets.UTF_8);
                    out.add(new Entry(p, CampaignSave.peek(text)));
                } catch (IOException | RuntimeException ignored) {
                    // 坏档不进列表
                }
            });
        } catch (IOException ignored) {
            return out;
        }
        out.sort(Comparator.comparing((Entry e) -> e.meta().savedAt()).reversed());
        return out;
    }

    public Path write(Campaign campaign) throws IOException {
        Files.createDirectories(dir);
        String savedAt = LocalDateTime.now().format(SHOW);
        String name = LocalDateTime.now().format(STAMP) + "-" + campaign.playerFactionId() + ".jhsave";
        Path file = dir.resolve(name);
        Path tmp = dir.resolve(name + ".tmp");
        Files.writeString(tmp, CampaignSave.encode(campaign, savedAt), StandardCharsets.UTF_8);
        Files.move(tmp, file);
        return file;
    }

    public Campaign read(Path file) throws IOException {
        String text = Files.readString(file, StandardCharsets.UTF_8);
        return CampaignSave.decode(text);
    }
}
