package org.cloudxmc.fishing.manager;

import org.cloudxmc.fishing.config.CareerRules;
import org.cloudxmc.fishing.config.CareerRules.Reward;
import java.io.IOException;
import java.nio.file.*;
import java.nio.channels.FileChannel;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** 只在生涯 IO 线程执行。待核对文件先持久化，Vault 结果未知时禁止自动重付。 */
public final class CareerLedger {
    public enum State { LOCKED, READY, PENDING, PAID }
    public record Profile(int species, Map<String,State> states) {}
    private final PlayerCatchStore store;
    private final Path claims;

    CareerLedger(Path history) {
        store = new PlayerCatchStore(history.resolve("players"));
        claims = history.resolve("claims");
    }

    private Path path(UUID id,Reward reward,String extension) {
        return claims.resolve(id.toString()).resolve(reward.key()+extension);
    }

    Profile profile(UUID id,CareerRules rules) throws IOException {
        Properties saved = store.read(id);
        int count = 0;
        Set<String> rarities = new HashSet<>();
        for (String key : saved.stringPropertyNames()) {
            if (!key.startsWith("fish.")) continue;
            count++;
            rarities.add(rules.tiers().getOrDefault(key.substring(5),""));
        }
        Map<String,State> states = new HashMap<>();
        for (Reward reward : rules.rewards()) {
            boolean earned = reward.species() ? count >= reward.target() :
                    rarities.contains(reward.tier()) || Boolean.parseBoolean(saved.getProperty("caught-tier."+reward.tier()));
            State state = !Files.notExists(path(id,reward,".paid")) ? State.PAID
                    : !Files.notExists(path(id,reward,".pending")) ? State.PENDING
                    : earned ? State.READY : State.LOCKED;
            states.put(reward.key(),state);
        }
        return new Profile(count, Map.copyOf(states));
    }

    boolean reserve(UUID id,CareerRules rules,Reward reward) throws IOException {
        if (!rules.rewards().contains(reward) || profile(id,rules).states().get(reward.key()) != State.READY) return false;
        Path file = path(id,reward,".pending");
        Files.createDirectories(file.getParent());
        try (var channel = FileChannel.open(file,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)) {
            var bytes = ByteBuffer.wrap((reward.coins()+" "+java.time.Instant.now()).getBytes(StandardCharsets.UTF_8));
            while (bytes.hasRemaining()) channel.write(bytes);
            channel.force(true);
        } catch (FileAlreadyExistsException e) { return false; }
        if (!Files.notExists(path(id,reward,".paid"))) {
            Files.delete(file);
            return false;
        }
        return true;
    }

    void finish(UUID id,Reward reward,boolean paid) throws IOException {
        Path pending = path(id,reward,".pending");
        if (!paid) { Files.delete(pending); return; }
        try { Files.move(pending,path(id,reward,".paid"),StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(pending,path(id,reward,".paid")); }
    }
}
