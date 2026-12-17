package vn.tutien;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Sự kiện server:
 *  linh_khi_trieu  - Linh Khí Triều Tịch: tu luyện & giết quái x2 linh khí
 *  thu_trieu       - Yêu Thú Triều: quái tràn ra từ vết nứt quanh người chơi
 *  boss_xam_lan    - Boss xâm lấn gần một người chơi ngẫu nhiên
 *  thien_tai_dia_bao - Rương báu xuất hiện, ai mở trước được
 */
final class Events implements Listener {

    static final List<String> TYPES = List.of("linh_khi_trieu", "thu_trieu", "boss_xam_lan", "thien_tai_dia_bao");

    private final TuTienPlugin plugin;
    private final NamespacedKey tideKey;

    private String active;          // sự kiện có thời hạn đang chạy
    private long endsAt;
    private long startedAt;
    private BossBar bar;
    private long nextAuto;
    private int tick;

    private Location treasure;       // rương báu
    private long treasureExpires;

    Events(TuTienPlugin plugin) {
        this.plugin = plugin;
        this.tideKey = new NamespacedKey(plugin, "tide_mob");
        scheduleNextAuto();
    }

    private void scheduleNextAuto() {
        nextAuto = System.currentTimeMillis() + plugin.getConfig().getLong("events.interval-minutes", 40) * 60_000L;
    }

    private static void all(String legacy) {
        org.bukkit.Bukkit.broadcast(Items.text(legacy));
    }

    /** Hệ số linh khí: Linh Khí Triều Tịch làm x2. */
    double qiMultiplier() {
        return "linh_khi_trieu".equals(active) ? plugin.getConfig().getDouble("events.qi-tide-multiplier", 2) : 1;
    }

    String active() {
        return active;
    }

    // ============================ BẮT ĐẦU / KẾT THÚC ============================

    boolean start(String type) {
        switch (type) {
            case "linh_khi_trieu" -> {
                if (active != null) return false;
                begin(type, plugin.getConfig().getInt("events.qi-tide-minutes", 10),
                        "&b&lLINH KHÍ TRIỀU TỊCH", BossBar.Color.BLUE);
                all("&b✧ &lLinh Khí Triều Tịch &bđã đến! Linh khí trời đất dâng trào, tu luyện và trảm yêu nhận &ex"
                        + plugin.getConfig().getDouble("events.qi-tide-multiplier", 2) + " &blinh khí!");
                titleAll("&b&lLINH KHÍ TRIỀU TỊCH", "&fLinh khí x2 trong " + plugin.getConfig().getInt("events.qi-tide-minutes", 10) + " phút");
                soundAll("minecraft:block.beacon.activate", 1.2f);
                soundAll("minecraft:block.amethyst_block.resonate", 0.8f);
            }
            case "thu_trieu" -> {
                if (active != null) return false;
                begin(type, plugin.getConfig().getInt("events.beast-tide-minutes", 5),
                        "&4&lYÊU THÚ TRIỀU", BossBar.Color.RED);
                all("&4☠ &lYêu Thú Triều &cập tới! Vết nứt không gian mở ra khắp nơi, yêu thú tràn ra! Trảm yêu nhận &ex2 &clinh khí.");
                titleAll("&4&lYÊU THÚ TRIỀU", "&cChuẩn bị chiến đấu!");
                soundAll("minecraft:event.raid.horn", 1f);
            }
            case "boss_xam_lan" -> {
                Player p = randomPlayer();
                if (p == null || plugin.bosses().randomDef() == null) return false;
                Location at = surface(p.getLocation(), 18, 28);
                if (at == null) return false;
                String id = plugin.bosses().randomDef().id();
                warnPillar(at);
                titleAll("&4&lBOSS XÂM LẤN", "&cGần &e" + p.getName());
                soundAll("minecraft:entity.wither.spawn", 0.8f);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> plugin.bosses().spawn(id, at), 60L);
            }
            case "thien_tai_dia_bao" -> {
                if (treasure != null) return false;
                Player p = randomPlayer();
                if (p == null) return false;
                Location at = surface(p.getLocation(), 25, 50);
                if (at == null) return false;
                placeTreasure(at);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void begin(String type, int minutes, String title, BossBar.Color color) {
        active = type;
        startedAt = System.currentTimeMillis();
        endsAt = startedAt + minutes * 60_000L;
        bar = BossBar.bossBar(Items.text(title), 1f, color, BossBar.Overlay.PROGRESS);
        for (Player p : plugin.getServer().getOnlinePlayers()) p.showBossBar(bar);
    }

    void stop() {
        if (active == null) return;
        if ("thu_trieu".equals(active)) {
            for (World w : plugin.getServer().getWorlds()) {
                for (LivingEntity e : w.getLivingEntities()) {
                    if (e.getPersistentDataContainer().has(tideKey)) {
                        w.spawnParticle(Particle.REVERSE_PORTAL, e.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.05);
                        e.remove();
                    }
                }
            }
            all("&aYêu Thú Triều đã rút đi. Các đạo hữu vất vả rồi!");
        } else if ("linh_khi_trieu".equals(active)) {
            all("&7Linh Khí Triều Tịch đã qua, linh khí trời đất trở lại bình thường.");
        }
        if (bar != null) for (Player p : plugin.getServer().getOnlinePlayers()) p.hideBossBar(bar);
        active = null;
        bar = null;
        scheduleNextAuto();
    }

    void showBar(Player p) {
        if (bar != null) p.showBossBar(bar);
    }

    // ============================ VÒNG LẶP (mỗi giây) ============================

    void tick() {
        tick++;
        long now = System.currentTimeMillis();

        // Tự động mở sự kiện
        if (plugin.getConfig().getBoolean("events.auto", true) && active == null && now >= nextAuto) {
            scheduleNextAuto();
            if (plugin.getServer().getOnlinePlayers().size() >= plugin.getConfig().getInt("events.min-players", 1)) {
                List<String> pool = new ArrayList<>(TYPES);
                java.util.Collections.shuffle(pool);
                for (String t : pool) if (plugin.getConfig().getBoolean("events.enable." + t, true) && start(t)) break;
            }
        }

        if (active != null) {
            if (now >= endsAt) {
                stop();
            } else {
                float pct = (float) (endsAt - now) / Math.max(1, endsAt - startedAt);
                bar.progress(Math.max(0, Math.min(1, pct)));
                String time = Items.duration(endsAt - now);
                if ("linh_khi_trieu".equals(active)) {
                    bar.name(Items.text("&b&lLINH KHÍ TRIỀU TỊCH &7- &fLinh khí x" + qiMultiplier() + " &7- còn " + time));
                    qiTideEffects();
                } else {
                    bar.name(Items.text("&4&lYÊU THÚ TRIỀU &7- &fTrảm yêu x2 linh khí &7- còn " + time));
                    if (tick % plugin.getConfig().getInt("events.beast-tide-wave-seconds", 12) == 0) beastWave();
                }
            }
        }

        // Rương báu: cột sáng chỉ đường, hết hạn thì biến mất
        if (treasure != null) {
            Block b = treasure.getBlock();
            if (b.getType() != Material.CHEST || now >= treasureExpires) {
                if (b.getType() == Material.CHEST && b.getState() instanceof Chest c) {
                    c.getBlockInventory().clear();
                    b.setType(Material.AIR);
                    all("&7Thiên Tài Địa Bảo đã ẩn mình, không ai tìm được...");
                }
                treasure = null;
            } else if (tick % 2 == 0) {
                Location c = treasure.clone().add(0.5, 1, 0.5);
                World w = c.getWorld();
                for (int y = 0; y < 40; y += 2) {
                    w.spawnParticle(Particle.DUST, c.clone().add(0, y, 0), 2, 0.1, 0.5, 0.1, 0, Effects.dust(Color.fromRGB(0xFFD700), 2f));
                }
                w.spawnParticle(Particle.END_ROD, c, 6, 0.4, 0.4, 0.4, 0.03);
                w.spawnParticle(Particle.WAX_ON, c, 6, 0.5, 0.5, 0.5, 0.5);
                Effects.ring(c.clone().add(0, -0.9, 0), 1.2, 16, Particle.DUST, Effects.dust(Color.fromRGB(0xFFF4A0), 1f));
            }
        }
    }

    /** Linh khí cực quang: dải sáng uốn lượn trên đầu mọi người + đốm linh khí bay lên. */
    private void qiTideEffects() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            Location base = p.getLocation().add(0, 12, 0);
            World w = p.getWorld();
            double phase = tick * 0.4;
            for (int i = -10; i <= 10; i++) {
                double x = i * 1.2;
                double z = Math.sin(phase + i * 0.35) * 4;
                double y = Math.sin(phase * 0.7 + i * 0.2) * 1.2;
                Color c = (i + tick) % 3 == 0 ? Color.fromRGB(0x55FFAA) : Color.fromRGB(0x55CCFF);
                w.spawnParticle(Particle.DUST, base.clone().add(x, y, z), 1, 0, 0.3, 0, 0, Effects.dust(c, 2.2f));
            }
            w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.5, 0), 3, 4, 0.5, 4, 0.02);
            w.spawnParticle(Particle.ENCHANT, p.getLocation().add(0, 1, 0), 6, 1.5, 1, 1.5, 0.5);
        }
    }

    // ============================ YÊU THÚ TRIỀU ============================

    private static final EntityType[] TIDE_MOBS = {
            EntityType.ZOMBIE, EntityType.SKELETON, EntityType.SPIDER, EntityType.HUSK, EntityType.STRAY,
            EntityType.VINDICATOR, EntityType.PILLAGER, EntityType.WITCH
    };

    private void beastWave() {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        int cap = plugin.getConfig().getInt("events.beast-tide-max-per-player", 12);
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (p.getGameMode() != GameMode.SURVIVAL || p.getWorld().getEnvironment() != World.Environment.NORMAL) continue;
            long near = p.getNearbyEntities(32, 16, 32).stream().filter(e -> e.getPersistentDataContainer().has(tideKey)).count();
            if (near >= cap) continue;
            Location rift = surface(p.getLocation(), 10, 18);
            if (rift == null) continue;
            int count = 2 + rng.nextInt(3);
            openRift(rift, () -> {
                for (int i = 0; i < count; i++) {
                    EntityType type = TIDE_MOBS[rng.nextInt(TIDE_MOBS.length)];
                    Entity e = rift.getWorld().spawnEntity(rift.clone().add(Effects.rnd(1.5), 0, Effects.rnd(1.5)), type);
                    e.getPersistentDataContainer().set(tideKey, PersistentDataType.BOOLEAN, true);
                    if (e instanceof Mob m) {
                        m.setTarget(p);
                        m.setRemoveWhenFarAway(true);
                    }
                    e.getWorld().spawnParticle(Particle.SOUL, e.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.03);
                }
            });
        }
    }

    /** Vết nứt không gian: xoáy tím 2 giây rồi mới thả quái ra. */
    private void openRift(Location at, Runnable then) {
        World w = at.getWorld();
        Effects.sound(at, "minecraft:block.portal.trigger", 0.8f, 1.6f);
        new org.bukkit.scheduler.BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                Location c = at.clone().add(0, 1.5, 0);
                double r = Math.min(1.5, t * 0.06);
                for (int i = 0; i < 16; i++) {
                    double a = t * 0.3 + Math.PI * 2 * i / 16;
                    w.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * r, Math.sin(a) * r * 1.4, 0), 1, 0, 0, 0, 0,
                            Effects.dust(i % 2 == 0 ? Color.fromRGB(0x7700AA) : Color.BLACK, 1.5f));
                }
                w.spawnParticle(Particle.REVERSE_PORTAL, c, 8, 0.3, 0.5, 0.3, 0.05);
                w.spawnParticle(Particle.SCULK_SOUL, at.clone().add(0, 0.2, 0), 1, 0.5, 0, 0.5, 0.02);
                if (++t >= 40) {
                    cancel();
                    w.spawnParticle(Particle.EXPLOSION, c, 1);
                    Effects.sound(at, "minecraft:entity.zombie_villager.converted", 1f, 0.5f);
                    then.run();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** Quái của Yêu Thú Triều: thưởng thêm linh thạch. Linh khí x2 tính ở plugin chính. */
    @EventHandler
    public void onTideKill(EntityDeathEvent e) {
        if (!e.getEntity().getPersistentDataContainer().has(tideKey)) return;
        Player k = e.getEntity().getKiller();
        if (k == null) return;
        if (ThreadLocalRandom.current().nextDouble() < 0.3) plugin.addStones(k, 1);
        e.getEntity().getWorld().spawnParticle(Particle.SOUL, e.getEntity().getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.05);
    }

    boolean isTideMob(Entity e) {
        return e.getPersistentDataContainer().has(tideKey);
    }

    // ============================ THIÊN TÀI ĐỊA BẢO ============================

    private void placeTreasure(Location at) {
        Block b = at.getBlock();
        b.setType(Material.CHEST);
        if (!(b.getState() instanceof Chest chest)) return;
        chest.customName(Items.text("&6&lThiên Tài Địa Bảo"));
        chest.update();
        Chest fresh = (Chest) b.getState();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        List<ItemStack> loot = new ArrayList<>();
        for (Map<?, ?> m : plugin.getConfig().getMapList("events.treasure-loot")) {
            String id = String.valueOf(m.get("item"));
            double chance = m.get("chance") instanceof Number n ? n.doubleValue() : 1;
            int amount = m.get("amount") instanceof Number n ? n.intValue() : 1;
            Items.Def d = plugin.items().def(id);
            if (d != null && rng.nextDouble() < chance) loot.add(plugin.items().make(d, amount));
        }
        if (loot.isEmpty() && plugin.items().def("trung_pham_linh_thach") != null) {
            loot.add(plugin.items().make(plugin.items().def("trung_pham_linh_thach"), 3));
        }
        for (ItemStack it : loot) fresh.getBlockInventory().setItem(rng.nextInt(27), it);
        treasure = b.getLocation();
        treasureExpires = System.currentTimeMillis() + plugin.getConfig().getLong("events.treasure-minutes", 10) * 60_000L;
        all("&6✦ &lThiên Tài Địa Bảo &6xuất thế gần &f" + (at.getBlockX() / 10 * 10) + ", " + (at.getBlockZ() / 10 * 10)
                + " &7(" + at.getWorld().getName() + ")&6! Theo cột kim quang mà tìm, ai đến trước được trước!");
        titleAll("&6&lTHIÊN TÀI ĐỊA BẢO", "&eTìm cột kim quang!");
        soundAll("minecraft:block.end_portal_frame.fill", 1.2f);
        Effects.sound(at, "minecraft:block.beacon.power_select", 2f, 1f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent e) {
        if (treasure == null || !(e.getPlayer() instanceof Player p)) return;
        if (!(e.getInventory().getHolder() instanceof Chest c) || !c.getLocation().equals(treasure)) return;
        treasure = null;
        all("&6✦ &e" + p.getName() + " &6đã đoạt được Thiên Tài Địa Bảo!");
        Location l = c.getLocation().add(0.5, 1, 0.5);
        l.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l, 80, 0.5, 0.8, 0.5, 0.4);
        l.getWorld().spawnParticle(Particle.FIREWORK, l, 40, 0.5, 0.5, 0.5, 0.2);
        Effects.sound(l, "minecraft:ui.toast.challenge_complete", 1f, 1.2f);
        // rương tự biến mất sau 60 giây
        Location loc = c.getLocation();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (loc.getBlock().getType() == Material.CHEST && loc.getBlock().getState() instanceof Chest ch) {
                ch.getBlockInventory().forEach(it -> {
                    if (it != null) loc.getWorld().dropItemNaturally(loc.clone().add(0.5, 0.5, 0.5), it);
                });
                ch.getBlockInventory().clear();
                loc.getBlock().setType(Material.AIR);
                loc.getWorld().spawnParticle(Particle.CLOUD, loc.clone().add(0.5, 0.5, 0.5), 20, 0.3, 0.3, 0.3, 0.02);
            }
        }, 1200L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreakTreasure(BlockBreakEvent e) {
        if (treasure != null && e.getBlock().getLocation().equals(treasure)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(Items.text("&cThiên Tài Địa Bảo không thể phá, hãy mở nó ra!"));
        }
    }

    // ============================ TIỆN ÍCH ============================

    private Player randomPlayer() {
        List<Player> list = new ArrayList<>();
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.SURVIVAL && p.getWorld().getEnvironment() == World.Environment.NORMAL) list.add(p);
        }
        return list.isEmpty() ? null : list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    /** Tìm điểm trên mặt đất (không phải nước/lava) cách tâm từ min đến max khối. */
    private static Location surface(Location center, double min, double max) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        World w = center.getWorld();
        for (int tries = 0; tries < 12; tries++) {
            double a = rng.nextDouble(Math.PI * 2);
            double d = rng.nextDouble(min, max);
            int x = (int) Math.floor(center.getX() + Math.cos(a) * d);
            int z = (int) Math.floor(center.getZ() + Math.sin(a) * d);
            if (!w.isChunkLoaded(x >> 4, z >> 4)) continue;
            Block top = w.getHighestBlockAt(x, z);
            if (top.isLiquid() || top.getType() == Material.AIR || top.getType().name().contains("LEAVES")) continue;
            if (Math.abs(top.getY() - center.getY()) > 20) continue;
            return top.getLocation().add(0.5, 1, 0.5);
        }
        return null;
    }

    private void warnPillar(Location at) {
        new org.bukkit.scheduler.BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                World w = at.getWorld();
                for (int y = 0; y < 30; y += 2) {
                    w.spawnParticle(Particle.DUST, at.clone().add(0, y, 0), 2, 0.2, 0.5, 0.2, 0, Effects.dust(Color.fromRGB(0xAA0000), 2.5f));
                }
                Effects.ring(at.clone().add(0, 0.1, 0), 3 - t * 0.05, 30, Particle.SOUL_FIRE_FLAME, null);
                if (++t >= 60) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void titleAll(String title, String sub) {
        Title t = Title.title(Items.text(title), Items.text(sub),
                Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(600)));
        for (Player p : plugin.getServer().getOnlinePlayers()) p.showTitle(t);
    }

    private void soundAll(String key, float pitch) {
        for (Player p : plugin.getServer().getOnlinePlayers()) p.playSound(p.getLocation(), key, 1f, pitch);
    }

    void cleanup() {
        if (bar != null) for (Player p : plugin.getServer().getOnlinePlayers()) p.hideBossBar(bar);
        if (treasure != null && treasure.getBlock().getState() instanceof Chest c) {
            c.getBlockInventory().clear();
            treasure.getBlock().setType(Material.AIR);
        }
    }
}
