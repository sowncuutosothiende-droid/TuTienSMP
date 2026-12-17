package vn.tutien;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Husk;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.Particle;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class TuTienPlugin extends JavaPlugin implements Listener {

    static final List<String> SKILLS = List.of("khinhcong", "hoacau", "hoixuan", "loiphap");

    private record Realm(String name, double cost, double chance, double health) {}

    private final List<Realm> realms = new ArrayList<>();
    private final Set<UUID> meditating = new HashSet<>();
    private NamespacedKey realmKey, qiKey, healthKey, stoneKey, rootKey, pillKey, bossKey,
            bonusKey, skillsKey, boostMultKey, boostUntilKey, guideKey, ascendedKey, guideVerKey;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private Sects sects;
    private Items items;
    private Guide guide;
    private Effects effects;
    private final Set<UUID> tribulating = new HashSet<>();
    private Bosses bosses;
    private Events events;
    private Npcs npcs;

    private static final String[] ROOTS = {"Kim", "Mộc", "Thủy", "Hỏa", "Thổ", "Thiên"};

    @Override
    public void onEnable() {
        saveDefaultConfig();
        realmKey = new NamespacedKey(this, "realm");
        qiKey = new NamespacedKey(this, "qi");
        healthKey = new NamespacedKey(this, "health");
        stoneKey = new NamespacedKey(this, "stone");
        rootKey = new NamespacedKey(this, "root");
        pillKey = new NamespacedKey(this, "pill");
        bossKey = new NamespacedKey(this, "boss");
        bonusKey = new NamespacedKey(this, "pill_bonus");
        skillsKey = new NamespacedKey(this, "skills");
        boostMultKey = new NamespacedKey(this, "boost_mult");
        boostUntilKey = new NamespacedKey(this, "boost_until");
        guideKey = new NamespacedKey(this, "guide_given");
        ascendedKey = new NamespacedKey(this, "ascended");
        guideVerKey = new NamespacedKey(this, "guide_version");
        guide = new Guide(this);
        effects = new Effects(this);
        sects = new Sects(this);
        getCommand("tongmon").setExecutor(sects);
        getServer().getPluginManager().registerEvents(sects, this);
        loadRealms();
        items = new Items(this);
        items.load();
        bosses = new Bosses(this);
        bosses.load();
        events = new Events(this);
        npcs = new Npcs(this);
        npcs.load();
        getServer().getPluginManager().registerEvents(bosses, this);
        getServer().getPluginManager().registerEvents(events, this);
        getServer().getPluginManager().registerEvents(npcs, this);
        getServer().getScheduler().runTaskTimer(this, bosses::tick, 10L, 10L);
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(items, this);
        getServer().getScheduler().runTaskTimer(this, () -> {
            tickMeditation();
            items.tickPassive();
            for (Player pl : getServer().getOnlinePlayers()) {
                effects.aura(pl, realm(pl));
                if (isAscended(pl)) effects.immortalAura(pl);
            }
            events.tick();
            npcs.tick();
        }, 20L, 20L);
        getServer().getOnlinePlayers().forEach(p -> { applyHealth(p); root(p); });
    }

    private void loadRealms() {
        realms.clear();
        for (Map<?, ?> m : getConfig().getMapList("realms")) {
            realms.add(new Realm(
                    String.valueOf(m.get("name")),
                    ((Number) m.get("cost")).doubleValue(),
                    ((Number) m.get("chance")).doubleValue(),
                    ((Number) m.get("health")).doubleValue()));
        }
        if (realms.isEmpty()) realms.add(new Realm("Phàm Nhân", 0, 1, 0));
    }

    // ===== Cảnh giới =====
    int realmCount() {
        return realms.size();
    }

    String realmName(int index) {
        return realms.get(Math.max(0, Math.min(index, realms.size() - 1))).name();
    }

    /** Nhận tên cảnh giới ("Trúc Cơ") hoặc số thứ tự ("2"). */
    int realmIndex(String value) {
        String v = value == null ? "" : value.trim();
        for (int i = 0; i < realms.size(); i++) {
            if (realms.get(i).name().equalsIgnoreCase(v)) return i;
        }
        try {
            return Math.max(0, Math.min(Integer.parseInt(v), realms.size() - 1));
        } catch (NumberFormatException e) {
            getLogger().warning("Không có cảnh giới tên '" + v + "', dùng Phàm Nhân.");
            return 0;
        }
    }

    Items items() { return items; }
    Bosses bosses() { return bosses; }
    Events events() { return events; }
    NamespacedKey bossKey() { return bossKey; }

    @Override
    public void onDisable() {
        if (bosses != null) bosses.cleanup();
        if (events != null) events.cleanup();
    }

    boolean isBoss(Entity e) {
        return e.getPersistentDataContainer().has(bossKey);
    }

    // Dữ liệu được lưu thẳng trên người chơi
    int realm(Player p) {
        int r = p.getPersistentDataContainer().getOrDefault(realmKey, PersistentDataType.INTEGER, 0);
        return Math.min(r, realms.size() - 1);
    }

    double qi(Player p) {
        return p.getPersistentDataContainer().getOrDefault(qiKey, PersistentDataType.DOUBLE, 0.0);
    }

    void setQi(Player p, double value) {
        p.getPersistentDataContainer().set(qiKey, PersistentDataType.DOUBLE, Math.max(0, value));
    }

    int stones(Player p) {
        return p.getPersistentDataContainer().getOrDefault(stoneKey, PersistentDataType.INTEGER, 0);
    }

    void addStones(Player p, int amount) {
        p.getPersistentDataContainer().set(stoneKey, PersistentDataType.INTEGER, Math.max(0, stones(p) + amount));
    }

    // ===== Dược lực đột phá (Độ Kiếp Đan, Trúc Cơ Đan...) =====
    double pillBonus(Player p) {
        var pdc = p.getPersistentDataContainer();
        Double b = pdc.get(bonusKey, PersistentDataType.DOUBLE);
        if (b != null) return b;
        return pdc.has(pillKey) ? 0.2 : 0; // dữ liệu bản cũ
    }

    void setPillBonus(Player p, double bonus) {
        p.getPersistentDataContainer().remove(pillKey);
        p.getPersistentDataContainer().set(bonusKey, PersistentDataType.DOUBLE, bonus);
    }

    private void clearPillBonus(Player p) {
        p.getPersistentDataContainer().remove(pillKey);
        p.getPersistentDataContainer().remove(bonusKey);
    }

    // ===== Chiêu đã lĩnh ngộ từ bí tịch =====
    Set<String> skills(Player p) {
        String raw = p.getPersistentDataContainer().getOrDefault(skillsKey, PersistentDataType.STRING, "");
        Set<String> set = new LinkedHashSet<>();
        for (String s : raw.split(",")) if (!s.isBlank()) set.add(s);
        return set;
    }

    boolean hasSkill(Player p, String id) {
        return skills(p).contains(id);
    }

    void learnSkill(Player p, String id) {
        Set<String> set = skills(p);
        set.add(id);
        p.getPersistentDataContainer().set(skillsKey, PersistentDataType.STRING, String.join(",", set));
    }

    // ===== Tăng tốc đả tọa (Ngọc Giản) =====
    void setBoost(Player p, double mult, long seconds) {
        p.getPersistentDataContainer().set(boostMultKey, PersistentDataType.DOUBLE, mult);
        p.getPersistentDataContainer().set(boostUntilKey, PersistentDataType.LONG,
                System.currentTimeMillis() + seconds * 1000);
    }

    private double boostMult(Player p) {
        long until = p.getPersistentDataContainer().getOrDefault(boostUntilKey, PersistentDataType.LONG, 0L);
        if (until < System.currentTimeMillis()) return 1;
        return p.getPersistentDataContainer().getOrDefault(boostMultKey, PersistentDataType.DOUBLE, 1.0);
    }

    private long boostLeft(Player p) {
        long until = p.getPersistentDataContainer().getOrDefault(boostUntilKey, PersistentDataType.LONG, 0L);
        return Math.max(0, until - System.currentTimeMillis());
    }

    // Linh căn được gieo ngẫu nhiên một lần duy nhất
    private String root(Player p) {
        String r = p.getPersistentDataContainer().get(rootKey, PersistentDataType.STRING);
        if (r == null) {
            ThreadLocalRandom rng = ThreadLocalRandom.current();
            r = rng.nextDouble() < 0.03 ? "Thiên" : ROOTS[rng.nextInt(5)];
            p.getPersistentDataContainer().set(rootKey, PersistentDataType.STRING, r);
            say(p, "Linh căn của bạn: " + r + " linh căn!", NamedTextColor.LIGHT_PURPLE);
        }
        return r;
    }

    private void applyHealth(Player p) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        if (max == null) return;
        for (AttributeModifier mod : new ArrayList<>(max.getModifiers())) {
            if (mod.getKey().equals(healthKey)) max.removeModifier(mod);
        }
        double bonus = realms.get(realm(p)).health()
                + (isAscended(p) ? getConfig().getDouble("ascension.health", 20) : 0);
        if (bonus > 0) {
            max.addModifier(new AttributeModifier(healthKey, bonus,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        }
        updateTab(p);
    }

    // Hiện cảnh giới trước tên trong bảng Tab
    private void updateTab(Player p) {
        if (!getConfig().getBoolean("show-realm-in-tab", true)) {
            p.playerListName(null);
            return;
        }
        String tag = isAscended(p) ? getConfig().getString("ascension.tab", "&6✦ Tiên Nhân ✦")
                : getConfig().getString("realm-color", "&e") + realmName(realm(p));
        p.playerListName(Items.text("&8[" + tag + "&8] &f" + p.getName()));
    }

    private static void say(CommandSender to, String text, NamedTextColor color) {
        to.sendMessage(Component.text(text, color));
    }

    private String status(Player p) {
        int r = realm(p);
        String next = r + 1 < realms.size() ? String.valueOf((long) realms.get(r + 1).cost()) : "MAX";
        return realms.get(r).name() + " | " + root(p) + " linh căn | Linh khí: " + (long) qi(p) + "/" + next
                + " | Linh thạch: " + stones(p);
    }

    Effects effects() {
        return effects;
    }

    private void tickMeditation() {
        double gain = getConfig().getDouble("qi-per-second", 2);
        for (UUID id : meditating) {
            Player p = getServer().getPlayer(id);
            if (p == null) continue;
            setQi(p, qi(p) + gain * (root(p).equals("Thiên") ? 2 : 1) * boostMult(p) * events.qiMultiplier());
            npcs.addProgress(p, "meditate", null, 1);
            effects.meditate(p, realm(p));
            p.sendActionBar(Component.text("Đang đả tọa... " + status(p), NamedTextColor.AQUA));
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";

        if (sub.equals("reload")) {
            if (!sender.hasPermission("tutien.admin")) {
                say(sender, "Bạn không có quyền.", NamedTextColor.RED);
                return true;
            }
            reloadConfig();
            loadRealms();
            items.load();
            bosses.load();
            npcs.load();
            getServer().getOnlinePlayers().forEach(this::applyHealth);
            say(sender, "Đã tải lại cấu hình và vật phẩm.", NamedTextColor.GREEN);
            return true;
        }

        if (sub.equals("give")) {
            give(sender, args);
            return true;
        }

        // /tutien set <người> <canhgioi|linhkhi> <giá trị>  (op, để thử)
        if (sub.equals("set")) {
            if (!sender.hasPermission("tutien.admin")) {
                say(sender, "Bạn không có quyền.", NamedTextColor.RED);
                return true;
            }
            Player target = args.length > 1 ? getServer().getPlayer(args[1]) : null;
            if (target == null || args.length < 4) {
                say(sender, "Dùng: /tutien set <người> <canhgioi|linhkhi> <giá trị>", NamedTextColor.YELLOW);
                return true;
            }
            switch (args[2].toLowerCase()) {
                case "canhgioi" -> {
                    int r = realmIndex(args[3]);
                    target.getPersistentDataContainer().set(realmKey, PersistentDataType.INTEGER, r);
                    applyHealth(target);
                    say(sender, "Đã đặt " + target.getName() + " thành " + realmName(r) + ".", NamedTextColor.GREEN);
                }
                case "linhkhi" -> {
                    try {
                        setQi(target, Double.parseDouble(args[3]));
                        say(sender, "Đã đặt linh khí của " + target.getName() + " = " + args[3], NamedTextColor.GREEN);
                    } catch (NumberFormatException ex) {
                        say(sender, "Giá trị không hợp lệ.", NamedTextColor.RED);
                    }
                }
                default -> say(sender, "Chỉ có: canhgioi, linhkhi", NamedTextColor.RED);
            }
            return true;
        }

        if (sub.equals("check") && args.length > 1) {
            Player target = getServer().getPlayer(args[1]);
            if (target == null) say(sender, "Người chơi không online.", NamedTextColor.RED);
            else check(sender, target);
            return true;
        }

        if (!(sender instanceof Player p)) {
            say(sender, "Lệnh này chỉ dùng trong game.", NamedTextColor.RED);
            return true;
        }

        switch (sub) {
            case "" -> say(p, status(p), NamedTextColor.GOLD);
            case "check" -> check(p, p);
            case "sach" -> giveGuide(p, true);
            case "kho" -> {
                if (!p.hasPermission("tutien.admin")) say(p, "Bạn không có quyền.", NamedTextColor.RED);
                else items.openKho(p);
            }
            case "toa" -> {
                if (meditating.remove(p.getUniqueId())) {
                    say(p, "Bạn đã xuất định.", NamedTextColor.YELLOW);
                } else {
                    meditating.add(p.getUniqueId());
                    effects.meditateStart(p);
                    say(p, "Bắt đầu đả tọa. Di chuyển hoặc bị đánh sẽ ngắt.", NamedTextColor.AQUA);
                }
            }
            case "dotpha" -> breakthrough(p);
            case "phithang" -> ascend(p);
            case "chieu" -> skill(p, args.length > 1 ? args[1].toLowerCase() : "");
            case "mua" -> buy(p, args.length > 1 ? args[1].toLowerCase() : "");
            case "top" -> top(p);
            case "boss" -> {
                if (!p.hasPermission("tutien.admin")) say(p, "Bạn không có quyền.", NamedTextColor.RED);
                else {
                    String id = args.length > 1 ? args[1].toLowerCase() : "yeu_vuong";
                    if (bosses.spawn(id, p.getLocation()) == null)
                        say(p, "Không có boss '" + id + "'. Có: " + String.join(", ", bosses.ids()), NamedTextColor.RED);
                }
            }
            case "sukien" -> {
                if (!p.hasPermission("tutien.admin")) say(p, "Bạn không có quyền.", NamedTextColor.RED);
                else if (args.length < 2) say(p, "Dùng: /tutien sukien <" + String.join("|", Events.TYPES) + "|dung>", NamedTextColor.YELLOW);
                else if (args[1].equalsIgnoreCase("dung")) { events.stop(); say(p, "Đã dừng sự kiện.", NamedTextColor.GREEN); }
                else if (!events.start(args[1].toLowerCase()))
                    say(p, "Không mở được (đang có sự kiện khác, sai tên, hoặc không tìm được chỗ).", NamedTextColor.RED);
            }
            case "npc" -> {
                if (!p.hasPermission("tutien.admin")) say(p, "Bạn không có quyền.", NamedTextColor.RED);
                else if (args.length > 2 && args[1].equalsIgnoreCase("tao")) {
                    if (!npcs.create(args[2].toLowerCase(), p.getLocation()))
                        say(p, "Loại NPC: " + String.join(", ", Npcs.TYPES.keySet()), NamedTextColor.RED);
                } else if (args.length > 1 && args[1].equalsIgnoreCase("xoa")) {
                    say(p, npcs.removeNearest(p) ? "Đã xóa NPC." : "Không có NPC nào trong 5 khối.", NamedTextColor.YELLOW);
                } else say(p, "Dùng: /tutien npc tao <" + String.join("|", Npcs.TYPES.keySet()) + "> hoặc /tutien npc xoa", NamedTextColor.YELLOW);
            }
            default -> { return false; }
        }
        return true;
    }

    private void breakthrough(Player p) {
        int r = realm(p);
        if (r + 1 >= realms.size()) {
            say(p, "Bạn đã đạt cảnh giới cao nhất.", NamedTextColor.GOLD);
            return;
        }
        Realm next = realms.get(r + 1);
        if (qi(p) < next.cost()) {
            say(p, "Chưa đủ linh khí. " + status(p), NamedTextColor.RED);
            return;
        }
        if (!tribulating.add(p.getUniqueId())) {
            say(p, "Bạn đang độ kiếp!", NamedTextColor.RED);
            return;
        }
        meditating.remove(p.getUniqueId());
        effects.tribulation(p, r + 1, () -> {
            tribulating.remove(p.getUniqueId());
            if (p.isOnline() && realm(p) == r && qi(p) >= next.cost()) resolveBreakthrough(p, r, next);
        });
    }

    private void resolveBreakthrough(Player p, int r, Realm next) {
        double bonus = pillBonus(p);
        clearPillBonus(p);

        if (ThreadLocalRandom.current().nextDouble() < next.chance() + bonus) {
            setQi(p, qi(p) - next.cost());
            p.getPersistentDataContainer().set(realmKey, PersistentDataType.INTEGER, r + 1);
            applyHealth(p);
            getServer().broadcast(Component.text(
                    p.getName() + " đã đột phá " + next.name() + "!", NamedTextColor.GOLD));
            effects.breakthroughSuccess(p, r + 1);
        } else {
            setQi(p, qi(p) - next.cost() * getConfig().getDouble("fail-loss", 0.3));
            p.setHealth(Math.max(1, p.getHealth() / 2));
            say(p, "Độ kiếp thất bại! Bạn bị thương và mất một phần linh khí.", NamedTextColor.RED);
            effects.breakthroughFail(p);
        }
    }

    // ===== Phi thăng: sau cảnh giới cao nhất =====
    boolean isAscended(Player p) {
        return p.getPersistentDataContainer().has(ascendedKey);
    }

    private void ascend(Player p) {
        if (isAscended(p)) {
            say(p, "Bạn đã là Tiên Nhân.", NamedTextColor.GOLD);
            return;
        }
        int r = realm(p);
        if (r + 1 < realms.size()) {
            say(p, "Phải đạt " + realmName(realms.size() - 1) + " mới có thể phi thăng. Hiện tại: " + realmName(r),
                    NamedTextColor.RED);
            return;
        }
        double cost = getConfig().getDouble("ascension.cost", 3000000);
        if (qi(p) < cost) {
            say(p, "Cần " + (long) cost + " linh khí để phi thăng. Hiện có: " + (long) qi(p), NamedTextColor.RED);
            return;
        }
        if (!tribulating.add(p.getUniqueId())) {
            say(p, "Bạn đang độ kiếp!", NamedTextColor.RED);
            return;
        }
        meditating.remove(p.getUniqueId());
        effects.ascension(p, () -> {
            tribulating.remove(p.getUniqueId());
            if (!p.isOnline() || qi(p) < cost) return;
            setQi(p, qi(p) - cost);
            p.getPersistentDataContainer().set(ascendedKey, PersistentDataType.BOOLEAN, true);
            applyHealth(p);
            applyFlight(p);
            effects.ascended(p);
            getServer().broadcast(Items.text("&6&l✦ " + p.getName() + " đã phi thăng thành Tiên Nhân! ✦"));
        });
    }

    private void applyFlight(Player p) {
        if (!isAscended(p) || !getConfig().getBoolean("ascension.flight", true)) return;
        if (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE) p.setAllowFlight(true);
    }

    @EventHandler
    public void onGameMode(org.bukkit.event.player.PlayerGameModeChangeEvent e) {
        getServer().getScheduler().runTask(this, () -> applyFlight(e.getPlayer()));
    }

    // Chiêu thức: tốn linh khí, có hồi chiêu, mở theo cảnh giới
    private void skill(Player p, String id) {
        int need;
        double cost;
        int seconds;
        switch (id) {
            case "khinhcong" -> { need = 1; cost = 10; seconds = 5; }
            case "hoacau" -> { need = 1; cost = 15; seconds = 3; }
            case "hoixuan" -> { need = 2; cost = 40; seconds = 20; }
            case "loiphap" -> { need = 3; cost = 80; seconds = 15; }
            default -> {
                say(p, "Chiêu: khinhcong, hoacau (Luyện Khí), hoixuan (Trúc Cơ), loiphap (Kim Đan)", NamedTextColor.YELLOW);
                return;
            }
        }
        if (realm(p) < need) {
            say(p, "Cảnh giới chưa đủ. Cần " + realmName(need) + ".", NamedTextColor.RED);
            return;
        }
        if (getConfig().getBoolean("skills-need-book", false) && !hasSkill(p, id)) {
            say(p, "Bạn chưa lĩnh ngộ chiêu này. Hãy tìm bí tịch tương ứng.", NamedTextColor.RED);
            return;
        }
        String key = p.getUniqueId() + ":" + id;
        long left = cooldowns.getOrDefault(key, 0L) - System.currentTimeMillis();
        if (left > 0) {
            say(p, "Hồi chiêu còn " + (left / 1000 + 1) + " giây.", NamedTextColor.RED);
            return;
        }
        if (qi(p) < cost) {
            say(p, "Không đủ linh khí.", NamedTextColor.RED);
            return;
        }

        switch (id) {
            case "khinhcong" -> {
                p.setVelocity(p.getLocation().getDirection().multiply(1.6).setY(0.9));
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 100, 0));
                effects.skill(p, id, null);
            }
            case "hoacau" -> {
                SmallFireball ball = p.launchProjectile(SmallFireball.class);
                ball.setIsIncendiary(false);
                effects.skill(p, id, null);
                effects.trail(ball, Particle.FLAME, 60);
            }
            case "hoixuan" -> {
                AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
                if (max != null) p.setHealth(Math.min(max.getValue(), p.getHealth() + 10));
                effects.skill(p, id, null);
            }
            case "loiphap" -> {
                if (!(p.getTargetEntity(20) instanceof LivingEntity target)) {
                    say(p, "Không có mục tiêu.", NamedTextColor.RED);
                    return;
                }
                target.getWorld().strikeLightningEffect(target.getLocation());
                effects.skill(p, id, target);
                target.damage(14, p);
            }
        }
        setQi(p, qi(p) - cost);
        cooldowns.put(key, System.currentTimeMillis() + seconds * 1000L);
    }

    // Mua đan dược: nay nhận vật phẩm thật vào túi
    private void buy(Player p, String item) {
        String id;
        int price;
        switch (item) {
            case "tukhi" -> { id = "tu_khi_dan"; price = 10; }
            case "hoihuyet" -> { id = "hoi_xuan_dan"; price = 5; }
            case "dokiep" -> { id = "do_kiep_dan"; price = 30; }
            default -> {
                say(p, "Đan dược: tukhi (10, +100 linh khí), hoihuyet (5, đầy máu), dokiep (30, +20% đột phá)", NamedTextColor.YELLOW);
                return;
            }
        }
        Items.Def def = items.def(id);
        if (def == null) {
            say(p, "Vật phẩm " + id + " chưa có trong items.yml.", NamedTextColor.RED);
            return;
        }
        if (stones(p) < price) {
            say(p, "Không đủ linh thạch.", NamedTextColor.RED);
            return;
        }
        addStones(p, -price);
        items.give(p, items.make(def, 1));
        p.sendMessage(Component.text("Đã mua ", NamedTextColor.GREEN).append(def.name())
                .append(Component.text(". Chuột phải để dùng.", NamedTextColor.GREEN)));
    }

    // /tutien give <người> <id> [số lượng]
    private void give(CommandSender sender, String[] args) {
        if (!sender.hasPermission("tutien.admin")) {
            say(sender, "Bạn không có quyền.", NamedTextColor.RED);
            return;
        }
        if (args.length < 3) {
            say(sender, "Dùng: /tutien give <người> <vật phẩm> [số lượng]", NamedTextColor.YELLOW);
            return;
        }
        Player target = getServer().getPlayer(args[1]);
        Items.Def def = items.def(args[2].toLowerCase());
        if (target == null) {
            say(sender, "Người chơi không online.", NamedTextColor.RED);
            return;
        }
        if (def == null) {
            say(sender, "Không có vật phẩm '" + args[2] + "'. Xem /tutien kho", NamedTextColor.RED);
            return;
        }
        int amount = 1;
        if (args.length > 3) {
            try {
                amount = Math.max(1, Math.min(2304, Integer.parseInt(args[3])));
            } catch (NumberFormatException e) {
                say(sender, "Số lượng không hợp lệ.", NamedTextColor.RED);
                return;
            }
        }
        int stack = def.stack() > 0 ? def.stack() : def.material().getMaxStackSize();
        for (int left = amount; left > 0; left -= stack) items.give(target, items.make(def, Math.min(stack, left)));
        sender.sendMessage(Component.text("Đã đưa " + amount + "x ", NamedTextColor.GREEN).append(def.name())
                .append(Component.text(" cho " + target.getName(), NamedTextColor.GREEN)));
    }

    // /tutien check [người]: bảng kiểm tra tu vi
    private void check(CommandSender viewer, Player p) {
        boolean self = viewer.equals(p);
        boolean full = self || viewer.hasPermission("tutien.admin");
        int r = realm(p);
        double q = qi(p);

        viewer.sendMessage(Items.text("&6&l====== Kiểm Tra Tu Vi: &e" + p.getName() + " &6&l======"));
        viewer.sendMessage(Items.text("&7Cảnh giới: &e&l" + realmName(r) + " &8(" + (r + 1) + "/" + realms.size() + ")"
                + (isAscended(p) ? " &6&l✦ TIÊN NHÂN ✦" : "")));
        viewer.sendMessage(Items.text("&7Linh căn: &d" + root(p) + " linh căn"
                + (root(p).equals("Thiên") ? " &8(x2 tốc độ tu luyện)" : "")));
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        viewer.sendMessage(Items.text("&7Sinh lực: &c" + Math.round(p.getHealth()) + "/" + Math.round(max == null ? 20 : max.getValue())
                + " &8(cảnh giới +" + (long) realms.get(r).health() + ")"));
        if (!full) {
            viewer.sendMessage(Items.text("&8(Chỉ xem được cảnh giới của người khác)"));
            return;
        }

        if (r + 1 < realms.size()) {
            Realm next = realms.get(r + 1);
            double pct = Math.min(1, q / Math.max(1, next.cost()));
            int bars = (int) Math.round(pct * 20);
            viewer.sendMessage(Items.text("&7Linh khí: &b" + (long) q + "&7/&b" + (long) next.cost()
                    + " &8[&a" + "|".repeat(bars) + "&7" + "|".repeat(20 - bars) + "&8] &f" + Math.round(pct * 100) + "%"));
            double bonus = pillBonus(p);
            double chance = Math.min(1, next.chance() + bonus);
            viewer.sendMessage(Items.text("&7Cảnh giới kế: &e" + next.name() + " &7| Tỉ lệ đột phá: &a"
                    + Math.round(chance * 100) + "%" + (bonus > 0 ? " &d(+" + Math.round(bonus * 100) + "% dược lực)" : "")));
            viewer.sendMessage(Items.text(q >= next.cost()
                    ? "&a» Linh khí đã đủ! Dùng /tutien dotpha để độ kiếp."
                    : "&8» Còn thiếu " + (long) (next.cost() - q) + " linh khí."));
        } else {
            double cost = getConfig().getDouble("ascension.cost", 3000000);
            if (isAscended(p)) {
                viewer.sendMessage(Items.text("&7Linh khí: &b" + (long) q + " &6(Đã phi thăng)"));
            } else {
                viewer.sendMessage(Items.text("&7Linh khí: &b" + (long) q + "&7/&b" + (long) cost + " &6(phi thăng)"));
                viewer.sendMessage(Items.text(q >= cost ? "&6» Đủ linh khí! Dùng /tutien phithang để phi thăng."
                        : "&8» Còn thiếu " + (long) (cost - q) + " linh khí để phi thăng."));
            }
        }

        viewer.sendMessage(Items.text("&7Linh thạch: &b" + stones(p)));
        Set<String> learned = skills(p);
        StringBuilder sk = new StringBuilder();
        String[] need = {"Luyện Khí", "Luyện Khí", "Trúc Cơ", "Kim Đan"};
        int[] needIdx = {1, 1, 2, 3};
        for (int i = 0; i < SKILLS.size(); i++) {
            String id = SKILLS.get(i);
            boolean realmOk = r >= needIdx[i];
            boolean bookOk = !getConfig().getBoolean("skills-need-book", false) || learned.contains(id);
            sk.append(realmOk && bookOk ? "&a" : "&8").append(id).append(realmOk ? "" : "(" + need[i] + ")").append(" ");
        }
        viewer.sendMessage(Items.text("&7Chiêu thức: " + sk.toString().trim()));
        long boost = boostLeft(p);
        if (boost > 0) {
            viewer.sendMessage(Items.text("&7Tăng tốc tu luyện: &ax" + boostMult(p) + " &8(còn " + Items.duration(boost) + ")"));
        }
        viewer.sendMessage(Items.text("&7Trạng thái: " + (meditating.contains(p.getUniqueId()) ? "&bĐang đả tọa" : "&fBình thường")));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!command.getName().equalsIgnoreCase("tutien")) return List.of();
        List<String> options = new ArrayList<>();
        if (args.length == 1) {
            options.addAll(Arrays.asList("check", "sach", "toa", "dotpha", "phithang", "chieu", "mua", "top"));
            if (sender.hasPermission("tutien.admin")) options.addAll(Arrays.asList("kho", "give", "set", "boss", "sukien", "npc", "reload"));
        } else if (args.length == 2) {
            switch (args[0].toLowerCase()) {
                case "chieu" -> options.addAll(SKILLS);
                case "mua" -> options.addAll(Arrays.asList("tukhi", "hoihuyet", "dokiep"));
                case "boss" -> options.addAll(bosses.ids());
                case "sukien" -> { options.addAll(Events.TYPES); options.add("dung"); }
                case "npc" -> options.addAll(Arrays.asList("tao", "xoa"));
                case "check", "give", "set" -> getServer().getOnlinePlayers().forEach(pl -> options.add(pl.getName()));
                default -> { }
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("npc") && args[1].equalsIgnoreCase("tao")) {
            options.addAll(Npcs.TYPES.keySet());
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set") && sender.hasPermission("tutien.admin")) {
            options.addAll(Arrays.asList("canhgioi", "linhkhi"));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("give") && sender.hasPermission("tutien.admin")) {
            items.all().forEach(d -> options.add(d.id()));
        }
        String last = args[args.length - 1].toLowerCase();
        options.removeIf(o -> !o.toLowerCase().startsWith(last));
        return options;
    }

    private void top(Player viewer) {
        say(viewer, "== Cao thủ đang online ==", NamedTextColor.GOLD);
        getServer().getOnlinePlayers().stream()
                .sorted(Comparator.<Player>comparingInt(this::realm).thenComparingDouble(this::qi).reversed())
                .limit(10)
                .forEach(p -> say(viewer, p.getName() + " - " + realms.get(realm(p)).name(), NamedTextColor.WHITE));
    }

    @EventHandler(ignoreCancelled = true)
    public void onMine(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL || !e.getBlock().getType().name().endsWith("_ORE")) return;
        // Chặn đào Silk Touch rồi đặt lại để cày
        if (p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) return;
        if (ThreadLocalRandom.current().nextDouble() < 0.25) {
            addStones(p, 1);
            p.sendActionBar(Component.text("+1 linh thạch", NamedTextColor.AQUA));
        }
    }

    private void interrupt(Player p) {
        if (meditating.remove(p.getUniqueId())) {
            say(p, "Đả tọa bị gián đoạn.", NamedTextColor.YELLOW);
        }
    }

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (e.hasChangedPosition()) interrupt(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (e.getEntity() instanceof Player p) interrupt(p);
    }

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        Player killer = e.getEntity().getKiller();
        if (killer == null || !(e.getEntity() instanceof Monster)) return;
        if (e.getEntity().getPersistentDataContainer().has(bossKey)) return; // thưởng boss ở Bosses
        if (ThreadLocalRandom.current().nextDouble() < 0.2) addStones(killer, 1);
        double gain = getConfig().getDouble("qi-per-kill", 15) * events.qiMultiplier()
                * (events.isTideMob(e.getEntity()) ? 2 : 1);
        setQi(killer, qi(killer) + gain);
        effects.absorb(e.getEntity().getLocation().add(0, 1, 0), killer);
        killer.sendActionBar(Component.text("+" + (long) gain + " linh khí", NamedTextColor.GREEN));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        applyHealth(e.getPlayer());
        root(e.getPlayer());
        applyFlight(e.getPlayer());
        events.showBar(e.getPlayer());
        effects.join(e.getPlayer(), realm(e.getPlayer()), isAscended(e.getPlayer()));
        if (getConfig().getBoolean("guide-book-on-first-join", true)) {
            Player jp = e.getPlayer();
            int ver = jp.getPersistentDataContainer().getOrDefault(guideVerKey, PersistentDataType.INTEGER, 0);
            if (!jp.getPersistentDataContainer().has(guideKey)) {
                giveGuide(jp, false);
            } else if (ver < Guide.VERSION) {
                jp.getPersistentDataContainer().set(guideVerKey, PersistentDataType.INTEGER, Guide.VERSION);
                items.give(jp, guide.book());
                say(jp, "Sách Tu Tiên Nhập Môn đã được cập nhật nội dung mới, mở ra xem nhé!", NamedTextColor.LIGHT_PURPLE);
            }
        }
    }

    // Tặng sách "Tu Tiên Nhập Môn"
    private void giveGuide(Player p, boolean byCommand) {
        if (byCommand) {
            String key = p.getUniqueId() + ":sach";
            long left = cooldowns.getOrDefault(key, 0L) - System.currentTimeMillis();
            if (left > 0) {
                say(p, "Chờ " + (left / 1000 + 1) + " giây nữa mới lấy sách được.", NamedTextColor.RED);
                return;
            }
            cooldowns.put(key, System.currentTimeMillis() + 60_000L);
        }
        p.getPersistentDataContainer().set(guideKey, PersistentDataType.BOOLEAN, true);
        p.getPersistentDataContainer().set(guideVerKey, PersistentDataType.INTEGER, Guide.VERSION);
        items.give(p, guide.book());
        say(p, byCommand ? "Đã nhận sách Tu Tiên Nhập Môn."
                : "Chào mừng đạo hữu! Bạn được tặng sách Tu Tiên Nhập Môn, mở ra đọc nhé.", NamedTextColor.LIGHT_PURPLE);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        meditating.remove(e.getPlayer().getUniqueId());
        tribulating.remove(e.getPlayer().getUniqueId());
    }
}
