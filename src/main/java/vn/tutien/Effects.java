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

    private static Particle.DustOptions dust(Color c, float size) {
        return new Particle.DustOptions(c, size);
    }

    private static void sound(Location at, String key, float volume, float pitch) {
        at.getWorld().playSound(at, key, volume, pitch);
    }

    private static void ring(Location center, double radius, int points, Particle particle, Object data) {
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

    /** Thiên kiếp kéo dài ~3 giây rồi gọi onDone. */
    void tribulation(Player p, int nextRealm, Runnable onDone) {
        if (!on("tribulation")) {
            p.getWorld().strikeLightningEffect(p.getLocation());
            onDone.run();
            return;
        }
        p.showTitle(Title.title(Items.text("&5&lTHIÊN KIẾP GIÁNG LÂM"),
                Items.text("&7Đang độ kiếp lên &e" + plugin.realmName(nextRealm) + "&7..."),
                Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(2600), Duration.ofMillis(300))));
        sound(p.getLocation(), "minecraft:entity.wither.ambient", 0.8f, 0.5f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }
                Location l = p.getLocation();
                World w = p.getWorld();
                // Mây kiếp xoay trên đầu
                Location cloud = l.clone().add(0, 5, 0);
                double rot = t * 0.25;
                for (int i = 0; i < 20; i++) {
                    double a = rot + Math.PI * 2 * i / 20;
                    double r = 2.5 + Math.sin(t * 0.3 + i) * 0.5;
                    w.spawnParticle(Particle.LARGE_SMOKE, cloud.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r), 1, 0, 0.1, 0, 0);
                }
                w.spawnParticle(Particle.DUST, cloud, 10, 1.2, 0.2, 1.2, 0, dust(Color.fromRGB(0x6A0DAD), 2f));
                // Linh khí bị hút lên trời
                w.spawnParticle(Particle.REVERSE_PORTAL, l.clone().add(0, 1, 0), 10, 0.4, 0.8, 0.4, 0.05);
                // Ba đạo thiên lôi
                if (t == 12 || t == 26 || t == 40) {
                    Location strike = l.clone().add(rnd(1.5), 0, rnd(1.5));
                    w.strikeLightningEffect(t == 40 ? l : strike);
                    w.spawnParticle(Particle.ELECTRIC_SPARK, l.clone().add(0, 1, 0), 60, 0.6, 1, 0.6, 0.3);
                    sound(l, "minecraft:entity.lightning_bolt.thunder", 1f, 0.8f + t / 100f);
                }
                if (++t > 56) {
                    cancel();
                    onDone.run();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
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
    private void pillar(Location base, Color c) {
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

    void weaponHit(LivingEntity victim, Color c) {
        if (!on("items")) return;
        victim.getWorld().spawnParticle(Particle.DUST, victim.getLocation().add(0, victim.getHeight() / 2, 0),
                12, 0.3, 0.4, 0.3, 0, dust(c, 1.2f));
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

    private static double rnd(double r) {
        return (Math.random() * 2 - 1) * r;
    }
}
