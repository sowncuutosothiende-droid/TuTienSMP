package vn.tutien;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.title.Title;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.time.Duration;

/** Toàn bộ hiệu ứng hình ảnh & âm thanh của Tu Tiên. Bật/tắt trong config.yml mục effects. */
final class Effects {

    /** Màu theo cảnh giới (0 = Phàm Nhân ... 10 = Chân Tiên), quá danh sách thì dùng màu cuối. */
    private static final Color[] REALM_COLORS = {
            Color.fromRGB(0xAAAAAA), // Phàm Nhân
            Color.fromRGB(0xFFFFFF), // Luyện Khí
            Color.fromRGB(0x55FF55), // Trúc Cơ
            Color.fromRGB(0xFFD700), // Kim Đan
            Color.fromRGB(0x55FFFF), // Nguyên Anh
            Color.fromRGB(0x5599FF), // Hóa Thần
            Color.fromRGB(0xAA55FF), // Luyện Hư
            Color.fromRGB(0xFF77DD), // Hợp Thể
            Color.fromRGB(0xFF4444), // Đại Thừa
            Color.fromRGB(0x8800CC), // Độ Kiếp
            Color.fromRGB(0xFFF4A0), // Chân Tiên
    };

    private final TuTienPlugin plugin;
    private long tick;

    Effects(TuTienPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean on(String key) {
        return plugin.getConfig().getBoolean("effects.enabled", true)
                && plugin.getConfig().getBoolean("effects." + key, true);
    }

    static Color color(int realm) {
        return REALM_COLORS[Math.max(0, Math.min(realm, REALM_COLORS.length - 1))];
    }

    static Particle.DustOptions dust(Color c, float size) {
        return new Particle.DustOptions(c, size);
    }

    static void sound(Location at, String key, float volume, float pitch) {
        at.getWorld().playSound(at, key, volume, pitch);
    }

    static void ring(Location center, double radius, int points, Particle particle, Object data) {
        World w = center.getWorld();
        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2 * i / points;
            Location l = center.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius);
            if (data == null) w.spawnParticle(particle, l, 1, 0, 0, 0, 0);
            else w.spawnParticle(particle, l, 1, 0, 0, 0, 0, data);
        }
    }

    // ======================= ĐẢ TỌA =======================

    /** Gọi mỗi giây cho người đang đả tọa: linh khí xoắn ốc tụ vào người. */
    void meditate(Player p, int realm) {
        if (!on("meditation")) return;
        Location base = p.getLocation();
        World w = p.getWorld();
        Particle.DustOptions d = dust(color(realm), 1.0f);
        double spin = (tick % 20) * 0.6;
        for (int i = 0; i < 16; i++) {
            double y = i * 0.13;
            double r = 1.2 - i * 0.06;
            double a = spin + i * 0.7;
            w.spawnParticle(Particle.DUST, base.clone().add(Math.cos(a) * r, y, Math.sin(a) * r), 1, 0, 0, 0, 0, d);
            w.spawnParticle(Particle.DUST, base.clone().add(Math.cos(a + Math.PI) * r, y, Math.sin(a + Math.PI) * r), 1, 0, 0, 0, 0, d);
        }
        w.spawnParticle(Particle.ENCHANT, base.clone().add(0, 1.8, 0), 12, 0.6, 0.4, 0.6, 0.6);
        ring(base.clone().add(0, 0.05, 0), 1.0, 14, Particle.END_ROD, null);
        if (tick % 4 == 0) sound(base, "minecraft:block.amethyst_block.chime", 0.4f, 1.4f);
    }

    void meditateStart(Player p) {
        if (!on("meditation")) return;
        Location l = p.getLocation();
        p.getWorld().spawnParticle(Particle.END_ROD, l.clone().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.05);
        sound(l, "minecraft:block.beacon.activate", 0.6f, 1.6f);
    }

    // ======================= HÀO QUANG CẢNH GIỚI =======================

    /** Gọi mỗi giây: người từ cảnh giới aura-min-realm trở lên có hào quang dưới chân. */
    void aura(Player p, int realm) {
        tick++;
        if (!on("realm-aura") || realm < plugin.getConfig().getInt("effects.aura-min-realm", 3)) return;
        if (p.isInvisible() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        Location feet = p.getLocation().add(0, 0.1, 0);
        ring(feet, 0.7, 10 + realm, Particle.DUST, dust(color(realm), 0.8f));
        if (realm >= 6) p.getWorld().spawnParticle(Particle.END_ROD, feet.clone().add(0, 1.2, 0), 2, 0.4, 0.6, 0.4, 0.01);
        if (realm >= 9) p.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, feet, 3, 0.4, 0, 0.4, 0.01);
        if (realm >= 10) p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, feet.clone().add(0, 2.2, 0), 2, 0.3, 0.1, 0.3, 0.02);
    }

    // ======================= ĐỘ KIẾP =======================

    /** Tên thiên kiếp theo cảnh giới sắp lên. */
    static String tribulationName(int nextRealm) {
        if (nextRealm >= 9) return "Cửu Cửu Thiên Kiếp";
        if (nextRealm >= 6) return "Cửu Trọng Lôi Kiếp";
        if (nextRealm >= 4) return "Tử Tiêu Lôi Kiếp";
        return "Tiểu Thiên Kiếp";
    }

    /** Thiên kiếp: số đạo lôi, độ lớn mây kiếp tăng theo cảnh giới. Xong thì gọi onDone. */
    void tribulation(Player p, int nextRealm, Runnable onDone) {
        int strikes = nextRealm >= 9 ? 9 : Math.min(8, 3 + nextRealm / 2);
        int interval = 14;
        int total = 12 + strikes * interval + 14;
        if (!on("tribulation")) {
            p.getWorld().strikeLightningEffect(p.getLocation());
            onDone.run();
            return;
        }
        String name = tribulationName(nextRealm);
        Color cloudColor = nextRealm >= 9 ? Color.fromRGB(0x550000) : nextRealm >= 6 ? Color.fromRGB(0x3A0066) : Color.fromRGB(0x6A0DAD);
        double cloudR = 2.5 + nextRealm * 0.35;
        double dmg = plugin.getConfig().getDouble("effects.tribulation-damage", 0);

        p.showTitle(Title.title(Items.text("&5&l" + name.toUpperCase()),
                Items.text("&7Độ kiếp lên &e" + plugin.realmName(nextRealm) + " &8- &c" + strikes + " đạo thiên lôi"),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2500), Duration.ofMillis(400))));
        p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, total, 3, false, false, false));
        if (nextRealm >= 8) {
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.DARKNESS, 60, 0, false, false, false));
        }
        sound(p.getLocation(), "minecraft:entity.wither.ambient", 0.8f, 0.5f);

        // Thiên địa dị tượng: báo cả server, nổi giông
        if (nextRealm >= plugin.getConfig().getInt("effects.announce-min-realm", 5)) {
            plugin.getServer().broadcast(Items.text("&5⚡ Thiên địa biến sắc! &e" + p.getName()
                    + " &5đang độ &c" + name + " &5để bước vào &e" + plugin.realmName(nextRealm) + "&5!"));
            for (Player o : plugin.getServer().getOnlinePlayers()) {
                if (!o.equals(p)) o.playSound(o.getLocation(), "minecraft:entity.lightning_bolt.thunder", 0.4f, 0.6f);
            }
            if (nextRealm >= 6 && on("tribulation-storm")) {
                World w = p.getWorld();
                w.setStorm(true);
                w.setThundering(true);
                w.setWeatherDuration(total + 200);
                w.setThunderDuration(total + 200);
            }
        }

        new BukkitRunnable() {
            int t = 0;
            int done = 0;
            int lastStrike = -100;
            Location lastAt = null;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                Location l = p.getLocation();
                World w = p.getWorld();
                double rot = t * 0.2;

                // Mây kiếp hai tầng xoáy ngược chiều
                Location cloud = l.clone().add(0, 6, 0);
                int pts = (int) (cloudR * 8);
                for (int i = 0; i < pts; i++) {
                    double a = rot + Math.PI * 2 * i / pts;
                    double r = cloudR + Math.sin(t * 0.3 + i) * 0.5;
                    w.spawnParticle(Particle.LARGE_SMOKE, cloud.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), 1, 0, 0.1, 0, 0);
                    double b = -rot + Math.PI * 2 * i / pts;
                    w.spawnParticle(Particle.DUST, cloud.clone().add(Math.cos(b) * r * 0.6, 0.5, Math.sin(b) * r * 0.6),
                            1, 0, 0, 0, 0, dust(cloudColor, 2.5f));
                }
                // Tia điện lóe trong mây, mưa tia lửa rơi xuống
                w.spawnParticle(Particle.ELECTRIC_SPARK, cloud, 6, cloudR / 2, 0.3, cloudR / 2, 0.1);
                if (t % 3 == 0) w.spawnParticle(Particle.FALLING_OBSIDIAN_TEAR, cloud, 4, cloudR / 2, 0.2, cloudR / 2, 0);
                // Linh khí bị hút lên
                w.spawnParticle(Particle.REVERSE_PORTAL, l.clone().add(0, 1, 0), 10, 0.4, 0.8, 0.4, 0.05);

                // Vòng cảnh báo đỏ co lại trước mỗi đạo lôi
                int next = 12 + done * interval;
                if (done < strikes && next - t <= 8 && next - t >= 0) {
                    ring(l.clone().add(0, 0.1, 0), 0.4 + (next - t) * 0.3, 24, Particle.DUST, dust(Color.fromRGB(0xFF2222), 1.2f));
                }

                // Giáng lôi
                if (done < strikes && t == next) {
                    done++;
                    boolean last = done == strikes;
                    Location at = last ? l : l.clone().add(rnd(1.2), 0, rnd(1.2));
                    w.strikeLightningEffect(at);
                    if (nextRealm >= 6) { // lôi phụ đánh xung quanh
                        w.strikeLightningEffect(l.clone().add(rnd(5), 0, rnd(5)));
                        w.strikeLightningEffect(l.clone().add(rnd(5), 0, rnd(5)));
                    }
                    w.spawnParticle(Particle.ELECTRIC_SPARK, at.clone().add(0, 1, 0), 80, 0.6, 1.2, 0.6, 0.4);
                    w.spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 30, 0.4, 1, 0.4, 0, dust(Color.fromRGB(0xBB88FF), 1.5f));
                    sound(l, "minecraft:entity.lightning_bolt.thunder", 1f, 0.7f + done * 0.05f);
                    sound(l, "minecraft:entity.lightning_bolt.impact", 1f, 0.8f);
                    if (last && nextRealm >= 6) {
                        w.spawnParticle(Particle.EXPLOSION_EMITTER, l, 1);
                        w.spawnParticle(Particle.SONIC_BOOM, l.clone().add(0, 1, 0), 1);
                        sound(l, "minecraft:entity.warden.sonic_boom", 1f, 0.7f);
                    }
                    if (dmg > 0 && p.getHealth() - dmg >= 1) p.damage(dmg);
                    p.sendActionBar(Items.text("&5⚡ Đạo thiên lôi thứ &e" + done + "&5/&e" + strikes
                            + (last ? " &c&l— ĐẠO CUỐI!" : "")));
                    lastStrike = t;
                    lastAt = at.clone();
                }
                // Sóng xung kích lan ra sau mỗi đạo lôi
                int since = t - lastStrike;
                if (lastAt != null && since > 0 && since <= 8) {
                    ring(lastAt.clone().add(0, 0.15, 0), since * 0.6, 20 + since * 4, Particle.ELECTRIC_SPARK, null);
                    if (since <= 3) ring(lastAt.clone().add(0, 0.15, 0), since * 0.6, 16, Particle.CLOUD, null);
                }

                if (++t > total) {
                    cancel();
                    onDone.run();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ======================= PHI THĂNG =======================

    /** Màn phi thăng ~12 giây: tiên môn mở, cột kim quang, người bay lên, rồi gọi onDone. */
    void ascension(Player p, Runnable onDone) {
        Location origin = p.getLocation().clone();
        World w = origin.getWorld();
        Color gold = Color.fromRGB(0xFFD700);
        Color white = Color.fromRGB(0xFFFFF0);

        plugin.getServer().broadcast(Items.text("&6&l✦ Tiên môn mở rộng! &e" + p.getName()
                + " &6đang &lPHI THĂNG&6! ✦"));
        for (Player o : plugin.getServer().getOnlinePlayers()) {
            o.playSound(o.getLocation(), "minecraft:block.end_portal.spawn", 0.6f, 1.2f);
            o.showTitle(Title.title(Items.text("&6&l✦ TIÊN MÔN MỞ RỘNG ✦"),
                    Items.text("&e" + p.getName() + " &7đang phi thăng..."),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofMillis(2500), Duration.ofMillis(500))));
        }
        if (!on("ascension")) {
            onDone.run();
            return;
        }
        w.setStorm(false);
        w.setThundering(false);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                Location l = p.getLocation();
                Location gate = origin.clone().add(0, 16, 0);
                double rot = t * 0.08;

                // Giai đoạn 1 (0-60): mây tan, kim quang từ trời giáng xuống
                if (t < 60) {
                    ring(gate, 2 + t * 0.15, 30, Particle.CLOUD, null);
                    double reach = 30 - t * 0.5;
                    for (double y = 30; y >= reach; y -= 1.5) {
                        w.spawnParticle(Particle.DUST, origin.clone().add(0, y, 0), 3, 0.2, 0.3, 0.2, 0, dust(gold, 2.5f));
                    }
                    w.spawnParticle(Particle.CHERRY_LEAVES, origin.clone().add(0, 8, 0), 6, 4, 1, 4, 0);
                    if (t == 0) sound(origin, "minecraft:block.beacon.power_select", 1f, 0.6f);
                    if (t == 59) {
                        p.addPotionEffect(new org.bukkit.potion.PotionEffect(
                                org.bukkit.potion.PotionEffectType.LEVITATION, 130, 0, false, false, false));
                        sound(origin, "minecraft:entity.player.levelup", 1f, 0.5f);
                    }
                }

                // Tiên môn: vòng vàng xoay trên trời (từ giây thứ 2)
                if (t >= 30) {
                    for (int i = 0; i < 40; i++) {
                        double a = rot + Math.PI * 2 * i / 40;
                        w.spawnParticle(Particle.DUST, gate.clone().add(Math.cos(a) * 4, 0, Math.sin(a) * 4), 1, 0, 0, 0, 0, dust(gold, 1.8f));
                        double b = -rot * 2 + Math.PI * 2 * i / 40;
                        w.spawnParticle(Particle.DUST, gate.clone().add(Math.cos(b) * 2.5, 0.2, Math.sin(b) * 2.5), 1, 0, 0, 0, 0, dust(white, 1.4f));
                    }
                    w.spawnParticle(Particle.END_ROD, gate, 8, 1.5, 0.1, 1.5, 0.02);
                    // cột sáng từ cổng xuống chỗ người
                    for (double y = 0; y < 16; y += 1) {
                        w.spawnParticle(Particle.END_ROD, origin.clone().add(rnd(0.4), y, rnd(0.4)), 1, 0, 0, 0, 0);
                    }
                }

                // Giai đoạn 2 (60-190): bay lên, linh quang xoắn quanh người
                if (t >= 60 && t < 190) {
                    for (int i = 0; i < 3; i++) {
                        double a = t * 0.4 + i * Math.PI * 2 / 3;
                        w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * 1.2, 1 + Math.sin(t * 0.1) * 0.8, Math.sin(a) * 1.2),
                                2, 0, 0, 0, 0, dust(i == 0 ? gold : white, 1.5f));
                    }
                    w.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 3, 0.3, 0.5, 0.3, 0.1);
                    w.spawnParticle(Particle.ENCHANT, l.clone().add(0, 1, 0), 10, 0.5, 0.8, 0.5, 1);
                    if (t % 20 == 0) {
                        sound(l, "minecraft:block.bell.resonate", 1f, 0.8f + (t - 60) / 200f);
                        ring(origin.clone().add(0, 0.2, 0), 1 + (t - 60) / 10.0, 40, Particle.DUST, dust(gold, 1.2f));
                    }
                }

                // Giai đoạn 3 (190): hóa tiên - bùng nổ ánh sáng
                if (t == 190) {
                    w.spawnParticle(Particle.TOTEM_OF_UNDYING, l, 300, 1.5, 1.5, 1.5, 0.8);
                    w.spawnParticle(Particle.FIREWORK, l, 150, 1, 1, 1, 0.4);
                    w.spawnParticle(Particle.END_ROD, l, 150, 0.5, 0.5, 0.5, 0.5);
                    for (int i = 1; i <= 5; i++) ring(l.clone(), i * 1.2, 30 + i * 8, Particle.DUST, dust(i % 2 == 0 ? white : gold, 2f));
                    p.addPotionEffect(new org.bukkit.potion.PotionEffect(
                            org.bukkit.potion.PotionEffectType.SLOW_FALLING, 600, 0, false, false, true));
                    for (Player o : plugin.getServer().getOnlinePlayers()) {
                        o.playSound(o.getLocation(), "minecraft:ui.toast.challenge_complete", 1f, 0.7f);
                        o.playSound(o.getLocation(), "minecraft:entity.ender_dragon.growl", 0.4f, 1.5f);
                    }
                    pillar(origin, gold);
                }
                // Mưa hoa sen vàng sau khi hóa tiên
                if (t > 190) w.spawnParticle(Particle.CHERRY_LEAVES, l.clone().add(0, 4, 0), 8, 3, 1, 3, 0);

                if (++t > 230) {
                    cancel();
                    onDone.run();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    void ascended(Player p) {
        for (Player o : plugin.getServer().getOnlinePlayers()) {
            o.showTitle(Title.title(Items.text("&6&l✦ PHI THĂNG THÀNH TIÊN ✦"),
                    Items.text("&e" + p.getName() + " &7đã chứng đạo thành &6Tiên Nhân"),
                    Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(4000), Duration.ofMillis(800))));
        }
    }

    /** Hào quang Tiên Nhân: vầng sáng trên đầu. */
    void immortalAura(Player p) {
        if (!on("realm-aura") || p.isInvisible() || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) return;
        ring(p.getLocation().add(0, 2.3, 0), 0.35, 12, Particle.DUST, dust(Color.fromRGB(0xFFD700), 0.7f));
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 1, 0.5, 0.7, 0.5, 0.005);
    }

    void breakthroughSuccess(Player p, int realm) {
        String name = plugin.realmName(realm);
        Location l = p.getLocation();
        if (on("tribulation")) {
            p.showTitle(Title.title(Items.text("&6&lĐỘT PHÁ THÀNH CÔNG"),
                    Items.text("&eBước vào &l" + name),
                    Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(3000), Duration.ofMillis(700))));
            World w = p.getWorld();
            w.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 120, 0.5, 1, 0.5, 0.5);
            for (int i = 0; i < 3; i++) ring(l.clone().add(0, 0.2 + i * 0.8, 0), 1.5 + i * 0.5, 30, Particle.DUST, dust(color(realm), 1.5f));
            pillar(l, color(realm));
            sound(l, "minecraft:ui.toast.challenge_complete", 1f, 1f);
            sound(l, "minecraft:entity.player.levelup", 1f, 0.7f);
        }
        if (on("broadcast-sound")) {
            for (Player other : plugin.getServer().getOnlinePlayers()) {
                if (!other.equals(p)) other.playSound(other.getLocation(), "minecraft:block.bell.resonate", 0.5f, 1.5f);
            }
        }
    }

    /** Cột sáng phóng lên trời. */
    void pillar(Location base, Color c) {
        new BukkitRunnable() {
            int y = 0;

            @Override
            public void run() {
                World w = base.getWorld();
                for (int i = 0; i < 4; i++, y++) {
                    Location l = base.clone().add(0, y * 0.5, 0);
                    w.spawnParticle(Particle.DUST, l, 6, 0.15, 0.1, 0.15, 0, dust(c, 2f));
                    w.spawnParticle(Particle.END_ROD, l, 1, 0.1, 0.1, 0.1, 0.01);
                }
                if (y > 60) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    void breakthroughFail(Player p) {
        if (!on("tribulation")) return;
        Location l = p.getLocation();
        p.showTitle(Title.title(Items.text("&4&lĐỘ KIẾP THẤT BẠI"),
                Items.text("&cKinh mạch tổn thương, linh khí tiêu tán"),
                Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(2500), Duration.ofMillis(600))));
        p.getWorld().spawnParticle(Particle.EXPLOSION, l.clone().add(0, 1, 0), 3, 0.5, 0.5, 0.5, 0);
        p.getWorld().spawnParticle(Particle.LARGE_SMOKE, l.clone().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.05);
        p.getWorld().spawnParticle(Particle.DUST, l.clone().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0, dust(Color.fromRGB(0x880000), 1.5f));
        sound(l, "minecraft:entity.generic.explode", 0.8f, 0.6f);
        sound(l, "minecraft:entity.wither.hurt", 0.6f, 0.5f);
    }

    // ======================= CHIÊU THỨC =======================

    void skill(Player p, String id, LivingEntity target) {
        if (!on("skills")) return;
        Location l = p.getLocation();
        World w = p.getWorld();
        switch (id) {
            case "khinhcong" -> {
                w.spawnParticle(Particle.GUST, l, 1, 0, 0, 0, 0);
                w.spawnParticle(Particle.CLOUD, l, 25, 0.4, 0.1, 0.4, 0.08);
                sound(l, "minecraft:entity.breeze.wind_burst", 1f, 1.2f);
                trail(p, Particle.CLOUD, 25);
            }
            case "hoacau" -> {
                w.spawnParticle(Particle.FLAME, p.getEyeLocation().add(l.getDirection()), 20, 0.2, 0.2, 0.2, 0.05);
                sound(l, "minecraft:entity.blaze.shoot", 1f, 1f);
            }
            case "hoixuan" -> {
                w.spawnParticle(Particle.HEART, l.clone().add(0, 2, 0), 8, 0.4, 0.3, 0.4);
                w.spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 1, 0), 30, 0.6, 0.8, 0.6);
                w.spawnParticle(Particle.CHERRY_LEAVES, l.clone().add(0, 2.5, 0), 30, 1, 0.3, 1);
                ring(l.clone().add(0, 0.1, 0), 1.2, 24, Particle.DUST, dust(Color.fromRGB(0x55FF55), 1.2f));
                sound(l, "minecraft:block.amethyst_block.resonate", 1f, 1.5f);
                sound(l, "minecraft:entity.player.levelup", 0.5f, 2f);
            }
            case "loiphap" -> {
                if (target == null) return;
                // Tia điện từ tay tới mục tiêu
                Vector from = p.getEyeLocation().toVector();
                Vector to = target.getLocation().add(0, target.getHeight() / 2, 0).toVector();
                Vector step = to.clone().subtract(from);
                int n = (int) Math.max(4, step.length() * 4);
                step.multiply(1.0 / n);
                Vector cur = from.clone();
                for (int i = 0; i < n; i++) {
                    cur.add(step);
                    w.spawnParticle(Particle.ELECTRIC_SPARK, cur.getX() + rnd(0.15), cur.getY() + rnd(0.15), cur.getZ() + rnd(0.15), 2, 0, 0, 0, 0);
                    w.spawnParticle(Particle.DUST, cur.getX(), cur.getY(), cur.getZ(), 1, 0, 0, 0, 0, dust(Color.fromRGB(0x99CCFF), 1f));
                }
                w.spawnParticle(Particle.ELECTRIC_SPARK, target.getLocation().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.4);
                sound(target.getLocation(), "minecraft:entity.lightning_bolt.impact", 1f, 1f);
            }
            default -> { }
        }
    }

    /** Vệt khói theo người/đạn trong vài tick. */
    void trail(Entity e, Particle particle, int ticks) {
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!e.isValid() || t++ > ticks || (e instanceof Projectile pr && pr.isOnGround())) {
                    cancel();
                    return;
                }
                e.getWorld().spawnParticle(particle, e.getLocation(), 3, 0.1, 0.1, 0.1, 0.01);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // ======================= VẬT PHẨM =======================

    void itemUse(Player p, String category) {
        if (!on("items")) return;
        Location l = p.getLocation().add(0, 1, 0);
        World w = p.getWorld();
        switch (category) {
            case "linh_thach" -> {
                w.spawnParticle(Particle.END_ROD, l, 15, 0.4, 0.6, 0.4, 0.03);
                w.spawnParticle(Particle.ENCHANT, l.clone().add(0, 0.8, 0), 30, 0.5, 0.5, 0.5, 1);
            }
            case "dan_duoc" -> w.spawnParticle(Particle.WITCH, l, 20, 0.4, 0.6, 0.4, 0.05);
            case "phu_chu" -> {
                w.spawnParticle(Particle.ENCHANT, l, 40, 0.5, 0.5, 0.5, 1);
                w.spawnParticle(Particle.WAX_ON, l, 15, 0.4, 0.5, 0.4, 0.5);
            }
            case "bi_tich" -> {
                w.spawnParticle(Particle.ENCHANT, l.clone().add(0, 0.8, 0), 60, 0.3, 0.3, 0.3, 1.5);
                sound(l, "minecraft:block.enchantment_table.use", 0.8f, 1.2f);
            }
            case "phap_bao" -> w.spawnParticle(Particle.FIREWORK, l, 20, 0.4, 0.5, 0.4, 0.05);
            case "lenh_bai" -> w.spawnParticle(Particle.WAX_ON, l, 20, 0.4, 0.5, 0.4, 0.5);
            case "linh_thao" -> w.spawnParticle(Particle.HAPPY_VILLAGER, l, 15, 0.4, 0.5, 0.4, 0);
            default -> w.spawnParticle(Particle.END_ROD, l, 10, 0.4, 0.5, 0.4, 0.02);
        }
    }

    /** Kiếm khí: vệt chém hình vòng cung trước mặt + tia lửa trên mục tiêu. */
    void weaponHit(Player attacker, LivingEntity victim, Color c) {
        if (!on("items")) return;
        World w = victim.getWorld();
        Location eye = attacker.getEyeLocation().subtract(0, 0.3, 0);
        Vector fwd = eye.getDirection().setY(0);
        if (fwd.lengthSquared() < 0.01) fwd = new Vector(1, 0, 0);
        fwd.normalize();
        Vector side = new Vector(-fwd.getZ(), 0, fwd.getX());
        for (int i = -6; i <= 6; i++) {
            double a = i / 6.0 * 1.1;
            Vector off = fwd.clone().multiply(Math.cos(a) * 1.6).add(side.clone().multiply(Math.sin(a) * 1.6));
            w.spawnParticle(Particle.DUST, eye.clone().add(off).add(0, -i * 0.04, 0), 1, 0, 0, 0, 0, dust(c, 1.3f));
        }
        w.spawnParticle(Particle.DUST, victim.getLocation().add(0, victim.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0, dust(c, 1.2f));
        w.spawnParticle(Particle.ENCHANTED_HIT, victim.getLocation().add(0, victim.getHeight() / 2, 0), 8, 0.3, 0.4, 0.3, 0.2);
    }

    /** Hút linh khí: đốm sáng bay từ xác quái về người giết. */
    void absorb(Location from, Player to) {
        if (!on("kill-absorb")) return;
        new BukkitRunnable() {
            int t = 0;
            final Location cur = from.clone();

            @Override
            public void run() {
                if (!to.isOnline() || to.getWorld() != cur.getWorld() || t++ > 20) {
                    cancel();
                    return;
                }
                Vector target = to.getLocation().add(0, 1, 0).toVector();
                Vector d = target.clone().subtract(cur.toVector());
                if (d.length() < 0.8) {
                    to.getWorld().spawnParticle(Particle.ENCHANT, to.getLocation().add(0, 1.5, 0), 15, 0.3, 0.3, 0.3, 1);
                    to.getWorld().spawnParticle(Particle.END_ROD, to.getLocation().add(0, 1, 0), 3, 0.2, 0.3, 0.2, 0.02);
                    cancel();
                    return;
                }
                cur.add(d.normalize().multiply(0.9));
                cur.getWorld().spawnParticle(Particle.DUST, cur, 2, 0.05, 0.05, 0.05, 0, dust(Color.fromRGB(0x66FFCC), 1.1f));
                cur.getWorld().spawnParticle(Particle.SOUL, cur, 1, 0, 0, 0, 0.005);
            }
        }.runTaskTimer(plugin, 2L, 1L);
    }

    /** Đại năng / Tiên Nhân vào server. */
    void join(Player p, int realm, boolean ascended) {
        if (!on("join")) return;
        int min = plugin.getConfig().getInt("effects.join-announce-min-realm", 6);
        if (!ascended && realm < min) return;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            Location l = p.getLocation();
            if (ascended) {
                plugin.getServer().broadcast(Items.text("&6✦ Tiên Nhân &e" + p.getName() + " &6giáng lâm nhân gian! ✦"));
                pillar(l, Color.fromRGB(0xFFD700));
                p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 80, 0.5, 1, 0.5, 0.4);
                for (Player o : plugin.getServer().getOnlinePlayers()) o.playSound(o.getLocation(), "minecraft:block.bell.resonate", 0.6f, 1.2f);
            } else {
                plugin.getServer().broadcast(Items.text("&5⚡ Đại năng &e" + plugin.realmName(realm) + " &f" + p.getName() + " &5xuất quan!"));
                for (int i = 1; i <= 3; i++) ring(l.clone().add(0, 0.1, 0), i * 1.2, 24 + i * 6, Particle.DUST, dust(color(realm), 1.4f));
                p.getWorld().spawnParticle(Particle.END_ROD, l.clone().add(0, 1, 0), 40, 0.5, 1, 0.5, 0.05);
                sound(l, "minecraft:block.beacon.power_select", 1f, 1.4f);
            }
        }, 40L);
    }

    // ======================= YÊU VƯƠNG =======================

    void bossSpawn(Location l) {
        if (!on("boss")) return;
        World w = l.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, l, 1);
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, l.clone().add(0, 1, 0), 120, 1.5, 2, 1.5, 0.05);
        w.spawnParticle(Particle.SCULK_SOUL, l.clone().add(0, 1, 0), 40, 1, 1, 1, 0.05);
        ring(l.clone().add(0, 0.1, 0), 3, 40, Particle.DUST, dust(Color.fromRGB(0x880000), 2f));
        for (Player p : w.getPlayers()) p.playSound(p.getLocation(), "minecraft:entity.wither.spawn", 0.7f, 0.8f);
    }

    void bossAura(LivingEntity boss) {
        if (!on("boss")) return;
        Location l = boss.getLocation();
        boss.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, l.clone().add(0, 0.2, 0), 6, 0.5, 0.1, 0.5, 0.01);
        boss.getWorld().spawnParticle(Particle.DUST, l.clone().add(0, 1, 0), 8, 0.5, 0.8, 0.5, 0, dust(Color.fromRGB(0x880000), 1.5f));
    }

    void bossDeath(Location l) {
        if (!on("boss")) return;
        World w = l.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, l, 2, 0.5, 0.5, 0.5);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, l.clone().add(0, 1, 0), 150, 0.8, 1.2, 0.8, 0.6);
        pillar(l, Color.fromRGB(0xFFD700));
        for (Player p : w.getPlayers()) p.playSound(p.getLocation(), "minecraft:ui.toast.challenge_complete", 0.8f, 0.8f);
    }

    static double rnd(double r) {
        return (Math.random() * 2 - 1) * r;
    }
}
