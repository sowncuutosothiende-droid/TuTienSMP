package vn.tutien;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.AreaEffectCloud;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/** Boss tu tiên: đọc từ bosses.yml, có thanh máu, bộ chiêu, cuồng bạo, chia thưởng theo sát thương. */
final class Bosses implements Listener {

    record Ability(String type, int cooldown, ConfigurationSection cfg) {}

    record Def(String id, EntityType type, String rawName, double health, double damage, double speed,
               double scale, BossBar.Color barColor, Color color, Material weapon, Material helmet,
               double qi, int stones, List<Items.Drop> drops, List<Ability> abilities) {}

    static final class Live {
        final UUID id;
        final Def def;
        final BossBar bar;
        final Set<UUID> viewers = new HashSet<>();
        final Map<String, Long> cooldowns = new HashMap<>();
        final Map<UUID, Double> damage = new HashMap<>();
        long nextCast;
        boolean enraged;

        Live(UUID id, Def def) {
            this.id = id;
            this.def = def;
            this.bar = BossBar.bossBar(Items.text(def.rawName()), 1f, def.barColor(), BossBar.Overlay.NOTCHED_10);
        }
    }

    private final TuTienPlugin plugin;
    private final NamespacedKey idKey, minionKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();
    private final Map<UUID, Live> live = new HashMap<>();

    Bosses(TuTienPlugin plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "boss_id");
        this.minionKey = new NamespacedKey(plugin, "minion");
    }

    // ============================ NẠP ============================

    void load() {
        File file = new File(plugin.getDataFolder(), "bosses.yml");
        if (!file.exists()) plugin.saveResource("bosses.yml", false);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        defs.clear();
        ConfigurationSection all = cfg.getConfigurationSection("bosses");
        if (all == null) return;
        for (String id : all.getKeys(false)) {
            ConfigurationSection s = all.getConfigurationSection(id);
            try {
                EntityType type = EntityType.valueOf(s.getString("type", "HUSK").toUpperCase(Locale.ROOT));
                if (!type.isAlive() || !type.isSpawnable()) throw new IllegalArgumentException("type phải là sinh vật");
                List<Ability> abilities = new ArrayList<>();
                for (Map<?, ?> m : s.getMapList("abilities")) {
                    YamlConfiguration a = new YamlConfiguration();
                    m.forEach((k, v) -> a.set(String.valueOf(k), v));
                    abilities.add(new Ability(a.getString("type", ""), a.getInt("cooldown", 15), a));
                }
                defs.put(id, new Def(id, type, s.getString("name", id),
                        s.getDouble("health", 300), s.getDouble("damage", 10), s.getDouble("speed", 0),
                        s.getDouble("scale", 1), barColor(s.getString("bar", "RED")),
                        Color.fromRGB(Integer.parseInt(s.getString("color", "#880000").replace("#", ""), 16)),
                        Material.matchMaterial(s.getString("weapon", "AIR")),
                        Material.matchMaterial(s.getString("helmet", "AIR")),
                        s.getDouble("reward.qi", 500), s.getInt("reward.stones", 30),
                        plugin.items().readDrops(s.getMapList("drops")), abilities));
            } catch (Exception ex) {
                plugin.getLogger().warning("Boss '" + id + "' lỗi: " + ex.getMessage());
            }
        }
        plugin.getLogger().info("Đã nạp " + defs.size() + " boss.");
        // Nhận lại boss còn sống sau khi reload / khởi động lại
        for (World w : plugin.getServer().getWorlds()) w.getLivingEntities().forEach(this::adopt);
    }

    private static BossBar.Color barColor(String s) {
        try {
            return BossBar.Color.valueOf(s.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return BossBar.Color.RED;
        }
    }

    /** Tên boss không màu, cho sách hướng dẫn. */
    List<String> names() {
        List<String> out = new ArrayList<>();
        for (Def d : defs.values()) {
            out.add(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText()
                    .serialize(Items.text(d.rawName())));
        }
        return out;
    }

    java.util.Collection<String> ids() {
        return defs.keySet();
    }

    Def randomDef() {
        List<Def> list = new ArrayList<>(defs.values());
        return list.isEmpty() ? null : list.get(ThreadLocalRandom.current().nextInt(list.size()));
    }

    boolean isMinion(Entity e) {
        return e.getPersistentDataContainer().has(minionKey);
    }

    // ============================ TRIỆU HỒI ============================

    LivingEntity spawn(String id, Location at) {
        Def d = defs.get(id);
        if (d == null) return null;
        plugin.effects().bossSpawn(at);
        Entity e = at.getWorld().spawnEntity(at, d.type());
        if (!(e instanceof LivingEntity boss)) {
            e.remove();
            return null;
        }
        boss.customName(Items.text(d.rawName()));
        boss.setCustomNameVisible(true);
        boss.setRemoveWhenFarAway(false);
        boss.setPersistent(true);
        boss.setCanPickupItems(false);
        boss.getPersistentDataContainer().set(plugin.bossKey(), PersistentDataType.BOOLEAN, true);
        boss.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
        attr(boss, Attribute.MAX_HEALTH, d.health());
        boss.setHealth(d.health());
        attr(boss, Attribute.ATTACK_DAMAGE, d.damage());
        if (d.speed() > 0) attr(boss, Attribute.MOVEMENT_SPEED, d.speed());
        if (d.scale() != 1) attr(boss, Attribute.SCALE, d.scale());
        attr(boss, Attribute.KNOCKBACK_RESISTANCE, 0.8);
        attr(boss, Attribute.FOLLOW_RANGE, 40);
        EntityEquipment eq = boss.getEquipment();
        if (eq != null) {
            if (d.weapon() != null && !d.weapon().isAir()) eq.setItemInMainHand(new ItemStack(d.weapon()));
            if (d.helmet() != null && !d.helmet().isAir()) eq.setHelmet(new ItemStack(d.helmet()));
            eq.setItemInMainHandDropChance(0);
            eq.setHelmetDropChance(0);
        }
        live.put(boss.getUniqueId(), new Live(boss.getUniqueId(), d));
        plugin.getServer().broadcast(Items.text("&4☠ " + d.rawName() + " &cđã xuất thế tại &f"
                + at.getBlockX() + ", " + at.getBlockY() + ", " + at.getBlockZ() + " &7(" + at.getWorld().getName() + ")"));
        return boss;
    }

    private static void attr(LivingEntity e, Attribute a, double v) {
        AttributeInstance i = e.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    private void adopt(Entity e) {
        if (!(e instanceof LivingEntity le) || live.containsKey(e.getUniqueId())) return;
        String id = e.getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        Def d = id == null ? null : defs.get(id);
        if (d != null && le.isValid()) live.put(e.getUniqueId(), new Live(e.getUniqueId(), d));
    }

    @EventHandler
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        e.getEntities().forEach(this::adopt);
    }

    // ============================ VÒNG LẶP ============================

    /** Gọi mỗi 10 tick. */
    void tick() {
        long now = System.currentTimeMillis();
        var it = live.values().iterator();
        while (it.hasNext()) {
            Live l = it.next();
            Entity ent = plugin.getServer().getEntity(l.id);
            if (!(ent instanceof LivingEntity boss) || !boss.isValid()) {
                if (ent == null || ent.isDead()) {
                    for (UUID v : l.viewers) {
                        Player p = plugin.getServer().getPlayer(v);
                        if (p != null) p.hideBossBar(l.bar);
                    }
                    it.remove();
                }
                continue; // chunk chưa nạp
            }
            double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
            float pct = (float) Math.max(0, Math.min(1, boss.getHealth() / max));
            l.bar.progress(pct);
            l.bar.name(Items.text(l.def.rawName() + " &7- &c" + Math.round(boss.getHealth()) + "&7/&c" + Math.round(max)
                    + (l.enraged ? " &4&l[CUỒNG BẠO]" : "")));
            updateViewers(l, boss);

            // Hào quang boss
            Location loc = boss.getLocation();
            World w = boss.getWorld();
            double h = boss.getHeight();
            Effects.ring(loc.clone().add(0, 0.1, 0), 1.2 * Math.max(1, l.def.scale()), 18, Particle.DUST, Effects.dust(l.def.color(), 1.4f));
            w.spawnParticle(Particle.SOUL_FIRE_FLAME, loc.clone().add(0, 0.2, 0), 4, 0.5, 0.1, 0.5, 0.01);
            w.spawnParticle(Particle.DUST, loc.clone().add(0, h / 2, 0), 6, 0.5, h / 3, 0.5, 0,
                    Effects.dust(l.enraged ? Color.RED : l.def.color(), 1.2f));
            if (l.enraged) w.spawnParticle(Particle.FLAME, loc.clone().add(0, h, 0), 4, 0.3, 0.2, 0.3, 0.02);

            // Cuồng bạo khi còn 50% máu
            if (!l.enraged && pct <= 0.5) enrage(l, boss);

            // Ra chiêu
            if (now >= l.nextCast && !l.def.abilities().isEmpty()) {
                List<Player> targets = targets(boss, 24);
                if (!targets.isEmpty()) {
                    List<Ability> ready = new ArrayList<>();
                    for (Ability a : l.def.abilities()) {
                        if (l.cooldowns.getOrDefault(a.type() + a.hashCode(), 0L) <= now) ready.add(a);
                    }
                    if (!ready.isEmpty()) {
                        Ability a = ready.get(ThreadLocalRandom.current().nextInt(ready.size()));
                        double cdMul = l.enraged ? 0.6 : 1;
                        l.cooldowns.put(a.type() + a.hashCode(), now + (long) (a.cooldown() * 1000 * cdMul));
                        l.nextCast = now + (l.enraged ? 2000 : 3500);
                        cast(l, boss, a, targets);
                    }
                }
            }
        }
    }

    private void updateViewers(Live l, LivingEntity boss) {
        Set<UUID> near = new HashSet<>();
        for (Player p : boss.getWorld().getPlayers()) {
            if (p.getLocation().distanceSquared(boss.getLocation()) <= 48 * 48) near.add(p.getUniqueId());
        }
        for (UUID v : l.viewers) {
            if (!near.contains(v)) {
                Player p = plugin.getServer().getPlayer(v);
                if (p != null) p.hideBossBar(l.bar);
            }
        }
        for (UUID v : near) {
            if (!l.viewers.contains(v)) {
                Player p = plugin.getServer().getPlayer(v);
                if (p != null) p.showBossBar(l.bar);
            }
        }
        l.viewers.clear();
        l.viewers.addAll(near);
    }

    private static List<Player> targets(LivingEntity boss, double r) {
        List<Player> out = new ArrayList<>();
        for (Player p : boss.getWorld().getPlayers()) {
            if (p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE) {
                if (p.getLocation().distanceSquared(boss.getLocation()) <= r * r) out.add(p);
            }
        }
        return out;
    }

    private void enrage(Live l, LivingEntity boss) {
        l.enraged = true;
        l.bar.color(BossBar.Color.RED);
        boss.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
        boss.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, 0, false, false));
        Location loc = boss.getLocation();
        World w = boss.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 1);
        w.spawnParticle(Particle.FLAME, loc.clone().add(0, 1, 0), 150, 1, 1.5, 1, 0.15);
        w.spawnParticle(Particle.DUST, loc.clone().add(0, 1, 0), 80, 1.2, 1.5, 1.2, 0, Effects.dust(Color.RED, 2f));
        for (int i = 1; i <= 4; i++) Effects.ring(loc.clone().add(0, 0.2, 0), i * 1.5, 30, Particle.FLAME, null);
        Effects.sound(loc, "minecraft:entity.ender_dragon.growl", 2f, 0.6f);
        for (UUID v : l.viewers) {
            Player p = plugin.getServer().getPlayer(v);
            if (p != null) p.sendMessage(Items.text("&4&l" + l.def.rawName() + " &4&lđã CUỒNG BẠO! &cChiêu thức mạnh và nhanh hơn!"));
        }
    }

    // ============================ CHIÊU THỨC ============================

    private void cast(Live l, LivingEntity boss, Ability a, List<Player> targets) {
        ConfigurationSection c = a.cfg();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        Player target = targets.get(rng.nextInt(targets.size()));
        double mult = l.enraged ? 1.3 : 1;
        String name = c.getString("name", null);
        if (name != null) {
            for (Player p : targets) p.sendActionBar(Items.text(l.def.rawName() + " &7thi triển &c" + name + "&7!"));
        }
        switch (a.type().toLowerCase(Locale.ROOT)) {
            case "lightning" -> lightning(boss, targets, c.getInt("count", 3), c.getDouble("damage", 8) * mult);
            case "shockwave" -> shockwave(boss, c.getDouble("radius", 6), c.getDouble("damage", 8) * mult);
            case "summon" -> summon(boss, c.getString("mob", "ZOMBIE"), c.getInt("count", 3) + (l.enraged ? 1 : 0));
            case "fire_rain" -> fireRain(boss, targets, c.getInt("seconds", 4));
            case "frost" -> frost(boss, c.getDouble("radius", 8), c.getDouble("damage", 4) * mult);
            case "blood_drain" -> bloodDrain(boss, c.getDouble("radius", 8), c.getDouble("damage", 5) * mult);
            case "teleport" -> teleport(boss, target);
            case "poison" -> poison(boss, target, c.getDouble("radius", 4));
            case "dash" -> dash(boss, target, c.getDouble("damage", 10) * mult);
            case "roar" -> roar(boss, c.getDouble("radius", 12));
            case "meteor" -> meteor(boss, target, c.getDouble("radius", 4), c.getDouble("damage", 14) * mult);
            default -> plugin.getLogger().warning("Chiêu boss không rõ: " + a.type());
        }
    }

    /** Thiên lôi: vòng cảnh báo 1 giây rồi giáng sét lên người chơi. */
    private void lightning(LivingEntity boss, List<Player> targets, int count, double damage) {
        Effects.sound(boss.getLocation(), "minecraft:entity.evoker.prepare_attack", 2f, 0.6f);
        boss.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, boss.getLocation().add(0, boss.getHeight(), 0), 60, 0.5, 0.5, 0.5, 0.3);
        List<Location> spots = new ArrayList<>();
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) spots.add(targets.get(rng.nextInt(targets.size())).getLocation().add(Effects.rnd(1.5), 0, Effects.rnd(1.5)));
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                for (Location s : spots) {
                    Effects.ring(s.clone().add(0, 0.1, 0), 1.8 - t * 0.08, 20, Particle.DUST, Effects.dust(Color.fromRGB(0xAA66FF), 1.3f));
                    s.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, s.clone().add(0, 4, 0), 3, 0.3, 0.3, 0.3, 0);
                }
                if (++t >= 20) {
                    cancel();
                    for (Location s : spots) {
                        s.getWorld().strikeLightningEffect(s);
                        s.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, s.clone().add(0, 1, 0), 60, 0.5, 1, 0.5, 0.4);
                        hurtNear(boss, s, 2.2, damage);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** Dậm đất: nhảy lên rồi đập xuống, sóng xung kích hất văng. */
    private void shockwave(LivingEntity boss, double radius, double damage) {
        boss.setVelocity(new Vector(0, 1.1, 0));
        Effects.sound(boss.getLocation(), "minecraft:entity.ravager.roar", 1.5f, 0.8f);
        new BukkitRunnable() {
            int t = 0;
            int wave = -1;
            Location center;

            @Override
            public void run() {
                if (!boss.isValid()) {
                    cancel();
                    return;
                }
                t++;
                if (wave < 0) {
                    boss.getWorld().spawnParticle(Particle.CLOUD, boss.getLocation(), 4, 0.3, 0.1, 0.3, 0.02);
                    if (t > 6 && (boss.isOnGround() || t > 30)) {
                        wave = 0;
                        center = boss.getLocation();
                        World w = center.getWorld();
                        w.spawnParticle(Particle.EXPLOSION_EMITTER, center, 1);
                        org.bukkit.block.data.BlockData ground = center.clone().subtract(0, 1, 0).getBlock().getBlockData();
                        if (ground.getMaterial().isAir()) ground = Material.DIRT.createBlockData();
                        w.spawnParticle(Particle.BLOCK, center.clone().add(0, 0.2, 0), 120, radius / 2, 0.1, radius / 2, 0.2, ground);
                        Effects.sound(center, "minecraft:entity.generic.explode", 2f, 0.6f);
                        Effects.sound(center, "minecraft:item.mace.smash_ground_heavy", 2f, 0.8f);
                        for (Player p : targets(boss, radius)) {
                            p.damage(damage, boss);
                            Vector v = p.getLocation().toVector().subtract(center.toVector()).setY(0);
                            if (v.lengthSquared() < 0.01) v = new Vector(1, 0, 0);
                            p.setVelocity(v.normalize().multiply(1.4).setY(0.7));
                        }
                    }
                } else {
                    wave++;
                    Effects.ring(center.clone().add(0, 0.2, 0), wave * radius / 8, 16 + wave * 5, Particle.CLOUD, null);
                    Effects.ring(center.clone().add(0, 0.3, 0), wave * radius / 8, 16 + wave * 5, Particle.DUST, Effects.dust(Color.fromRGB(0x8B5A2B), 1.5f));
                    if (wave >= 8) cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** Triệu hồi lâu la qua vết nứt không gian. */
    private void summon(LivingEntity boss, String mob, int count) {
        EntityType type;
        try {
            type = EntityType.valueOf(mob.toUpperCase(Locale.ROOT));
        } catch (Exception e) {
            return;
        }
        Location c = boss.getLocation();
        Effects.sound(c, "minecraft:entity.evoker.prepare_summon", 2f, 0.7f);
        for (int i = 0; i < count; i++) {
            double a = Math.PI * 2 * i / count;
            Location at = c.clone().add(Math.cos(a) * 3, 0, Math.sin(a) * 3);
            at.setY(at.getWorld().getHighestBlockYAt(at) + 1);
            if (Math.abs(at.getY() - c.getY()) > 4) at = c.clone();
            Location spot = at;
            new BukkitRunnable() {
                int t = 0;

                @Override
                public void run() {
                    spot.getWorld().spawnParticle(Particle.REVERSE_PORTAL, spot.clone().add(0, 1, 0), 15, 0.3, 0.8, 0.3, 0.05);
                    spot.getWorld().spawnParticle(Particle.SCULK_SOUL, spot.clone().add(0, 0.2, 0), 2, 0.3, 0, 0.3, 0.02);
                    if (++t >= 20) {
                        cancel();
                        Entity m = spot.getWorld().spawnEntity(spot, type);
                        m.getPersistentDataContainer().set(minionKey, PersistentDataType.BOOLEAN, true);
                        if (m instanceof Mob mobE && boss instanceof Mob) {
                            List<Player> t2 = targets(boss, 24);
                            if (!t2.isEmpty()) mobE.setTarget(t2.get(0));
                        }
                        spot.getWorld().spawnParticle(Particle.SOUL, spot.clone().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.05);
                        Effects.sound(spot, "minecraft:entity.zombie_villager.cure", 0.6f, 1.6f);
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }
    }

    /** Hỏa vũ: cầu lửa rơi từ trời xuống chỗ người chơi. */
    private void fireRain(LivingEntity boss, List<Player> targets, int seconds) {
        Effects.sound(boss.getLocation(), "minecraft:entity.blaze.ambient", 2f, 0.5f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!boss.isValid() || t++ > seconds * 4) {
                    cancel();
                    return;
                }
                for (Player p : targets) {
                    if (!p.isOnline() || p.getWorld() != boss.getWorld()) continue;
                    Location sky = p.getLocation().add(Effects.rnd(4), 14, Effects.rnd(4));
                    SmallFireball fb = sky.getWorld().spawn(sky, SmallFireball.class, b -> {
                        b.setShooter(boss);
                        b.setIsIncendiary(false);
                        b.setDirection(new Vector(Effects.rnd(0.1), -1, Effects.rnd(0.1)));
                        b.setVelocity(new Vector(0, -1.2, 0));
                    });
                    plugin.effects().trail(fb, Particle.FLAME, 40);
                }
            }
        }.runTaskTimer(plugin, 0L, 5L);
    }

    /** Băng phong: đóng băng mọi người xung quanh. */
    private void frost(LivingEntity boss, double radius, double damage) {
        Location c = boss.getLocation();
        World w = c.getWorld();
        Effects.sound(c, "minecraft:block.glass.break", 2f, 0.5f);
        Effects.sound(c, "minecraft:entity.player.hurt_freeze", 2f, 0.8f);
        for (int i = 1; i <= 5; i++) Effects.ring(c.clone().add(0, 0.2, 0), radius * i / 5, 20 + i * 6, Particle.SNOWFLAKE, null);
        w.spawnParticle(Particle.SNOWFLAKE, c.clone().add(0, 2, 0), 200, radius / 2, 1.5, radius / 2, 0.05);
        w.spawnParticle(Particle.DUST, c.clone().add(0, 1, 0), 80, radius / 2, 1, radius / 2, 0, Effects.dust(Color.fromRGB(0xAEE8FF), 1.6f));
        for (Player p : targets(boss, radius)) {
            p.damage(damage, boss);
            p.setFreezeTicks(Math.max(p.getFreezeTicks(), 200));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 3));
            p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 80, 1));
            w.spawnParticle(Particle.ITEM_SNOWBALL, p.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.05);
        }
    }

    /** Huyết tế: hút máu người xung quanh hồi cho boss, có tia máu nối về. */
    private void bloodDrain(LivingEntity boss, double radius, double damage) {
        Location c = boss.getLocation().add(0, boss.getHeight() / 2, 0);
        World w = c.getWorld();
        Effects.sound(c, "minecraft:entity.warden.heartbeat", 2f, 0.6f);
        Effects.sound(c, "minecraft:entity.wither.shoot", 1f, 0.5f);
        double healed = 0;
        for (Player p : targets(boss, radius)) {
            p.damage(damage, boss);
            healed += damage;
            Vector from = p.getLocation().add(0, 1, 0).toVector();
            Vector dir = c.toVector().subtract(from);
            int n = (int) Math.max(4, dir.length() * 3);
            dir.multiply(1.0 / n);
            for (int i = 0; i < n; i++) {
                from.add(dir);
                w.spawnParticle(Particle.DUST, from.getX(), from.getY(), from.getZ(), 2, 0.05, 0.05, 0.05, 0, Effects.dust(Color.fromRGB(0xAA0000), 1.3f));
            }
            w.spawnParticle(Particle.DAMAGE_INDICATOR, p.getLocation().add(0, 1, 0), 6, 0.3, 0.4, 0.3, 0.1);
        }
        if (healed > 0) {
            double max = boss.getAttribute(Attribute.MAX_HEALTH).getValue();
            boss.setHealth(Math.min(max, boss.getHealth() + healed * 2));
            w.spawnParticle(Particle.HEART, c.clone().add(0, boss.getHeight() / 2, 0), 5, 0.4, 0.3, 0.4);
        }
        Effects.ring(boss.getLocation().add(0, 0.1, 0), radius, 50, Particle.DUST, Effects.dust(Color.fromRGB(0x660000), 1.5f));
    }

    /** Thuấn di ra sau lưng mục tiêu. */
    private void teleport(LivingEntity boss, Player target) {
        Location from = boss.getLocation();
        Vector back = target.getLocation().getDirection().setY(0);
        if (back.lengthSquared() < 0.01) back = new Vector(1, 0, 0);
        Location to = target.getLocation().subtract(back.normalize().multiply(2));
        to.setY(target.getLocation().getY());
        if (!to.getBlock().isPassable() || !to.clone().add(0, 1, 0).getBlock().isPassable()) to = target.getLocation();
        to.setDirection(target.getLocation().toVector().subtract(to.toVector()));
        World w = from.getWorld();
        w.spawnParticle(Particle.PORTAL, from.clone().add(0, 1, 0), 80, 0.4, 0.8, 0.4, 0.5);
        w.spawnParticle(Particle.REVERSE_PORTAL, from.clone().add(0, 1, 0), 40, 0.4, 0.8, 0.4, 0.05);
        Effects.sound(from, "minecraft:entity.enderman.teleport", 1.5f, 0.6f);
        boss.teleport(to);
        w.spawnParticle(Particle.PORTAL, to.clone().add(0, 1, 0), 80, 0.4, 0.8, 0.4, 0.5);
        Effects.sound(to, "minecraft:entity.enderman.teleport", 1.5f, 0.6f);
        if (boss instanceof Mob m) m.setTarget(target);
    }

    /** Độc vụ: mây độc tại chỗ mục tiêu. */
    private void poison(LivingEntity boss, Player target, double radius) {
        Location at = target.getLocation();
        Effects.sound(boss.getLocation(), "minecraft:entity.witch.throw", 2f, 0.6f);
        at.getWorld().spawn(at, AreaEffectCloud.class, cloud -> {
            cloud.setRadius((float) radius);
            cloud.setDuration(140);
            cloud.setRadiusPerTick(-0.01f);
            cloud.setColor(Color.fromRGB(0x44AA00));
            cloud.setSource(boss);
            cloud.addCustomEffect(new PotionEffect(PotionEffectType.POISON, 80, 1), true);
            cloud.addCustomEffect(new PotionEffect(PotionEffectType.NAUSEA, 100, 0), true);
        });
        at.getWorld().spawnParticle(Particle.DUST, at.clone().add(0, 1, 0), 60, radius / 2, 0.6, radius / 2, 0, Effects.dust(Color.fromRGB(0x55CC00), 1.6f));
        Effects.sound(at, "minecraft:block.brewing_stand.brew", 1f, 0.5f);
    }

    /** Lao tới: xông thẳng vào mục tiêu, chém đòn mạnh. */
    private void dash(LivingEntity boss, Player target, double damage) {
        Vector dir = target.getLocation().toVector().subtract(boss.getLocation().toVector());
        if (dir.lengthSquared() < 0.01) return;
        Effects.sound(boss.getLocation(), "minecraft:entity.ravager.attack", 2f, 0.8f);
        boss.setVelocity(dir.clone().setY(0).normalize().multiply(Math.min(2.4, dir.length() / 4 + 0.8)).setY(0.25));
        new BukkitRunnable() {
            int t = 0;
            boolean hit = false;

            @Override
            public void run() {
                if (!boss.isValid() || t++ > 14) {
                    cancel();
                    return;
                }
                Location l = boss.getLocation().add(0, boss.getHeight() / 2, 0);
                boss.getWorld().spawnParticle(Particle.SWEEP_ATTACK, l, 1, 0, 0, 0, 0);
                boss.getWorld().spawnParticle(Particle.CRIT, l, 10, 0.4, 0.4, 0.4, 0.2);
                if (!hit) {
                    for (Player p : targets(boss, 2.5)) {
                        hit = true;
                        p.damage(damage, boss);
                        p.setVelocity(boss.getVelocity().clone().setY(0.5).multiply(1.2));
                        boss.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, p.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.1);
                        Effects.sound(p.getLocation(), "minecraft:entity.player.attack.crit", 1.5f, 0.7f);
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** Gầm thét: làm yếu, tối mắt người chơi xung quanh. */
    private void roar(LivingEntity boss, double radius) {
        Location c = boss.getLocation().add(0, boss.getHeight() * 0.8, 0);
        World w = c.getWorld();
        Effects.sound(c, "minecraft:entity.warden.roar", 2f, 0.8f);
        w.spawnParticle(Particle.SONIC_BOOM, c, 1);
        new BukkitRunnable() {
            int i = 0;

            @Override
            public void run() {
                Effects.ring(boss.getLocation().add(0, 1, 0), ++i * radius / 6, 20 + i * 6, Particle.SCULK_SOUL, null);
                if (i >= 6) cancel();
            }
        }.runTaskTimer(plugin, 0L, 2L);
        for (Player p : targets(boss, radius)) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 1));
            p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 80, 0));
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));
        }
    }

    /** Thiên thạch: vòng cảnh báo 2 giây, sau đó thiên thạch lửa rơi xuống nổ (không phá khối). */
    private void meteor(LivingEntity boss, Player target, double radius, double damage) {
        Location at = target.getLocation();
        World w = at.getWorld();
        Effects.sound(boss.getLocation(), "minecraft:entity.blaze.shoot", 2f, 0.4f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                t++;
                Effects.ring(at.clone().add(0, 0.1, 0), radius, 30, Particle.DUST, Effects.dust(Color.fromRGB(0xFF3300), 1.4f));
                Effects.ring(at.clone().add(0, 0.1, 0), radius * t / 40, 20, Particle.FLAME, null);
                // thiên thạch rơi
                Location rock = at.clone().add(0, 20 - t * 0.5, 0);
                w.spawnParticle(Particle.LAVA, rock, 2, 0.3, 0.3, 0.3, 0);
                w.spawnParticle(Particle.FLAME, rock, 15, 0.5, 0.5, 0.5, 0.05);
                w.spawnParticle(Particle.LARGE_SMOKE, rock.clone().add(0, 1, 0), 5, 0.4, 0.6, 0.4, 0.02);
                if (t >= 40) {
                    cancel();
                    w.spawnParticle(Particle.EXPLOSION_EMITTER, at, 2, 0.5, 0.2, 0.5);
                    w.spawnParticle(Particle.LAVA, at, 40, radius / 2, 0.3, radius / 2, 0);
                    w.spawnParticle(Particle.FLAME, at.clone().add(0, 0.5, 0), 150, radius / 2, 0.5, radius / 2, 0.2);
                    Effects.sound(at, "minecraft:entity.generic.explode", 3f, 0.5f);
                    hurtNear(boss, at, radius, damage);
                    for (Player p : targets(boss, 40)) {
                        if (p.getLocation().distanceSquared(at) <= radius * radius) p.setFireTicks(80);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void hurtNear(LivingEntity boss, Location at, double r, double damage) {
        for (Player p : at.getWorld().getPlayers()) {
            if (p.getGameMode() != org.bukkit.GameMode.SURVIVAL && p.getGameMode() != org.bukkit.GameMode.ADVENTURE) continue;
            if (p.getLocation().distanceSquared(at) <= r * r) p.damage(damage, boss);
        }
    }

    // ============================ SỰ KIỆN ============================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent e) {
        Live l = live.get(e.getEntity().getUniqueId());
        if (l == null) return;
        Entity src = e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : e.getDamager();
        if (src instanceof Player p) {
            l.damage.merge(p.getUniqueId(), e.getFinalDamage(), Double::sum);
            e.getEntity().getWorld().spawnParticle(Particle.DUST, e.getEntity().getLocation().add(0, 1, 0), 6, 0.3, 0.5, 0.3, 0,
                    Effects.dust(l.def.color(), 1.2f));
        }
    }

    /** Boss không bị cháy dưới nắng, không biến đổi (zombie → drowned...). */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent e) {
        if (live.containsKey(e.getEntity().getUniqueId()) && !(e instanceof org.bukkit.event.entity.EntityCombustByEntityEvent)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent e) {
        if (live.containsKey(e.getEntity().getUniqueId())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        Live l = live.remove(e.getEntity().getUniqueId());
        if (l == null) return;
        for (UUID v : l.viewers) {
            Player p = plugin.getServer().getPlayer(v);
            if (p != null) p.hideBossBar(l.bar);
        }
        e.setDroppedExp(Math.max(e.getDroppedExp(), 200));
        Location loc = e.getEntity().getLocation();
        plugin.effects().bossDeath(loc);
        for (Items.Drop d : l.def.drops()) plugin.items().roll(d, null, e.getDrops());

        // Chia thưởng theo sát thương
        double total = l.damage.values().stream().mapToDouble(Double::doubleValue).sum();
        List<Map.Entry<UUID, Double>> ranking = new ArrayList<>(l.damage.entrySet());
        ranking.sort(Map.Entry.<UUID, Double>comparingByValue(Comparator.reverseOrder()));
        plugin.getServer().broadcast(Items.text("&6&l⚔ " + l.def.rawName() + " &6&lđã bị trảm! ⚔"));
        int rank = 0;
        for (Map.Entry<UUID, Double> en : ranking) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null) continue;
            double share = total <= 0 ? 1 : en.getValue() / total;
            double bonus = rank == 0 ? 1.5 : 1;
            long qi = Math.round(l.def.qi() * Math.max(0.2, share) * bonus);
            int stones = (int) Math.round(l.def.stones() * Math.max(0.2, share) * bonus);
            plugin.setQi(p, plugin.qi(p) + qi);
            plugin.addStones(p, stones);
            p.sendMessage(Items.text("&e+" + qi + " linh khí, +" + stones + " linh thạch &7(" + Math.round(share * 100) + "% sát thương)"));
            if (rank < 3) {
                String medal = rank == 0 ? "&6🥇" : rank == 1 ? "&7🥈" : "&c🥉";
                plugin.getServer().broadcast(Items.text(medal + " &f" + p.getName() + " &7- " + Math.round(en.getValue()) + " sát thương"));
            }
            rank++;
        }
    }

    void cleanup() {
        for (Live l : live.values()) {
            for (UUID v : l.viewers) {
                Player p = plugin.getServer().getPlayer(v);
                if (p != null) p.hideBossBar(l.bar);
            }
        }
    }

    int aliveCount() {
        return live.size();
    }
}
