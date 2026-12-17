package vn.tutien;

import net.kyori.adventure.text.Component;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** NPC: Đan Các (bán đan, phù), Tàng Kinh Các (bí tịch, pháp bảo), Nhiệm Vụ Đường (nhiệm vụ hằng ngày). */
final class Npcs implements Listener {

    record Npc(String type, String name, Villager.Profession profession, Color color) {}

    record ShopItem(String item, int amount, int price, int realm) {}

    record Quest(String id, String name, String type, String mob, int amount, double qi, int stones,
                 Map<String, Integer> items) {}

    static final Map<String, Npc> TYPES = new LinkedHashMap<>();

    static {
        TYPES.put("dan_cac", new Npc("dan_cac", "&d&lĐan Các Chưởng Quỹ", Villager.Profession.CLERIC, Color.fromRGB(0xCC66FF)));
        TYPES.put("tang_kinh_cac", new Npc("tang_kinh_cac", "&6&lTàng Kinh Các Trưởng Lão", Villager.Profession.LIBRARIAN, Color.fromRGB(0xFFCC33)));
        TYPES.put("nhiem_vu", new Npc("nhiem_vu", "&a&lNhiệm Vụ Đường Chấp Sự", Villager.Profession.CARTOGRAPHER, Color.fromRGB(0x55FF77)));
    }

    static final class ShopHolder implements InventoryHolder {
        Inventory inv;
        final List<ShopItem> items;
        ShopHolder(List<ShopItem> items) { this.items = items; }
        @Override public Inventory getInventory() { return inv; }
    }

    static final class QuestHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    private final TuTienPlugin plugin;
    private final NamespacedKey npcKey, qDay, qId, qProg, qDone;
    private final Map<String, List<ShopItem>> shops = new LinkedHashMap<>();
    private final Map<String, String> shopTitles = new LinkedHashMap<>();
    private final List<Quest> quests = new ArrayList<>();
    private int tick;

    Npcs(TuTienPlugin plugin) {
        this.plugin = plugin;
        npcKey = new NamespacedKey(plugin, "npc");
        qDay = new NamespacedKey(plugin, "quest_day");
        qId = new NamespacedKey(plugin, "quest_id");
        qProg = new NamespacedKey(plugin, "quest_progress");
        qDone = new NamespacedKey(plugin, "quest_done");
    }

    void load() {
        File file = new File(plugin.getDataFolder(), "npcs.yml");
        if (!file.exists()) plugin.saveResource("npcs.yml", false);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        shops.clear();
        shopTitles.clear();
        quests.clear();
        ConfigurationSection sh = cfg.getConfigurationSection("shops");
        if (sh != null) {
            for (String id : sh.getKeys(false)) {
                List<ShopItem> list = new ArrayList<>();
                for (Map<?, ?> m : sh.getMapList(id + ".items")) {
                    String item = String.valueOf(m.get("item"));
                    if (plugin.items().def(item) == null) {
                        plugin.getLogger().warning("Cửa hàng " + id + ": không có vật phẩm " + item);
                        continue;
                    }
                    list.add(new ShopItem(item, num(m.get("amount"), 1), num(m.get("price"), 10),
                            plugin.realmIndex(String.valueOf(m.get("realm") == null ? "0" : m.get("realm")))));
                }
                shops.put(id, list);
                shopTitles.put(id, sh.getString(id + ".title", id));
            }
        }
        for (Map<?, ?> m : cfg.getMapList("quests")) {
            Map<String, Integer> items = new LinkedHashMap<>();
            if (m.get("items") instanceof Map<?, ?> im) im.forEach((k, v) -> items.put(String.valueOf(k), num(v, 1)));
            quests.add(new Quest(String.valueOf(m.get("id")), String.valueOf(m.get("name")),
                    String.valueOf(m.get("type")), m.get("mob") == null ? null : String.valueOf(m.get("mob")).toUpperCase(Locale.ROOT),
                    num(m.get("amount"), 10), m.get("qi") instanceof Number n ? n.doubleValue() : 0,
                    num(m.get("stones"), 0), items));
        }
    }

    private static int num(Object o, int def) {
        return o instanceof Number n ? n.intValue() : def;
    }

    // ============================ TẠO / XÓA NPC ============================

    boolean create(String type, Location at) {
        Npc n = TYPES.get(type);
        if (n == null) return false;
        at.getWorld().spawn(at, Villager.class, v -> {
            v.customName(Items.text(n.name()));
            v.setCustomNameVisible(true);
            v.setProfession(n.profession());
            v.setVillagerLevel(5);
            v.setAI(false);
            v.setInvulnerable(true);
            v.setSilent(true);
            v.setPersistent(true);
            v.setRemoveWhenFarAway(false);
            v.setCollidable(false);
            v.getPersistentDataContainer().set(npcKey, PersistentDataType.STRING, type);
        });
        World w = at.getWorld();
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.3);
        Effects.ring(at.clone().add(0, 0.1, 0), 1.2, 30, Particle.DUST, Effects.dust(n.color(), 1.5f));
        Effects.sound(at, "minecraft:entity.villager.celebrate", 1f, 1f);
        return true;
    }

    boolean removeNearest(Player p) {
        Entity best = null;
        double bestD = 25;
        for (Entity e : p.getNearbyEntities(5, 3, 5)) {
            if (!e.getPersistentDataContainer().has(npcKey)) continue;
            double d = e.getLocation().distanceSquared(p.getLocation());
            if (d < bestD) {
                bestD = d;
                best = e;
            }
        }
        if (best == null) return false;
        best.getWorld().spawnParticle(Particle.CLOUD, best.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.05);
        best.remove();
        return true;
    }

    // ============================ HIỆU ỨNG (mỗi giây) ============================

    void tick() {
        tick++;
        for (World w : plugin.getServer().getWorlds()) {
            for (Villager v : w.getEntitiesByClass(Villager.class)) {
                String type = v.getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
                Npc n = type == null ? null : TYPES.get(type);
                if (n == null) continue;
                Location l = v.getLocation();
                // Nhìn về người chơi gần nhất
                Player near = null;
                double best = 64;
                for (Player p : w.getPlayers()) {
                    double d = p.getLocation().distanceSquared(l);
                    if (d < best) {
                        best = d;
                        near = p;
                    }
                }
                if (near == null) continue; // không ai gần thì khỏi vẽ hiệu ứng
                Location look = l.clone();
                look.setDirection(near.getEyeLocation().toVector().subtract(v.getEyeLocation().toVector()));
                v.setRotation(look.getYaw(), look.getPitch());
                // Hào quang + chữ bay
                double a = tick * 0.5;
                w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a) * 0.8, 0.2, Math.sin(a) * 0.8), 2, 0, 0, 0, 0, Effects.dust(n.color(), 1f));
                w.spawnParticle(Particle.DUST, l.clone().add(Math.cos(a + Math.PI) * 0.8, 0.2, Math.sin(a + Math.PI) * 0.8), 2, 0, 0, 0, 0, Effects.dust(n.color(), 1f));
                w.spawnParticle(Particle.ENCHANT, l.clone().add(0, 2.4, 0), 4, 0.3, 0.2, 0.3, 0.5);
                if (type.equals("nhiem_vu") && tick % 2 == 0) {
                    w.spawnParticle(Particle.HAPPY_VILLAGER, l.clone().add(0, 2.6, 0), 2, 0.1, 0.1, 0.1, 0);
                }
            }
        }
    }

    // ============================ TƯƠNG TÁC ============================

    @EventHandler(priority = EventPriority.LOW)
    public void onClick(PlayerInteractEntityEvent e) {
        String type = e.getRightClicked().getPersistentDataContainer().get(npcKey, PersistentDataType.STRING);
        if (type == null) return;
        e.setCancelled(true);
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Effects.sound(p.getLocation(), "minecraft:entity.villager.yes", 1f, 1f);
        if (type.equals("nhiem_vu")) openQuest(p);
        else openShop(p, type);
    }

    @EventHandler(ignoreCancelled = true)
    public void onNpcDamage(EntityDamageEvent e) {
        if (e.getEntity().getPersistentDataContainer().has(npcKey)) e.setCancelled(true);
    }

    // ---------- Cửa hàng ----------

    private void openShop(Player p, String id) {
        List<ShopItem> list = shops.getOrDefault(id, List.of());
        ShopHolder h = new ShopHolder(list);
        int size = Math.min(54, Math.max(9, (list.size() + 8) / 9 * 9));
        Inventory inv = plugin.getServer().createInventory(h, size,
                Items.text(shopTitles.getOrDefault(id, "&8Cửa hàng") + " &8| &b" + plugin.stones(p) + " linh thạch"));
        h.inv = inv;
        for (int i = 0; i < list.size() && i < size; i++) {
            ShopItem s = list.get(i);
            ItemStack icon = plugin.items().make(plugin.items().def(s.item()), s.amount());
            ItemMeta m = icon.getItemMeta();
            List<Component> lore = m.lore() == null ? new ArrayList<>() : new ArrayList<>(m.lore());
            lore.add(Component.empty());
            lore.add(Items.text("&7Giá: &b" + s.price() + " linh thạch"));
            if (s.realm() > 0) lore.add(Items.text((plugin.realm(p) >= s.realm() ? "&a" : "&c") + "Cần: " + plugin.realmName(s.realm())));
            lore.add(Items.text(plugin.stones(p) >= s.price() ? "&e» Bấm để mua" : "&c» Không đủ linh thạch"));
            m.lore(lore);
            icon.setItemMeta(m);
            inv.setItem(i, icon);
        }
        p.openInventory(inv);
    }

    private void buy(Player p, ShopHolder h, int slot) {
        if (slot < 0 || slot >= h.items.size()) return;
        ShopItem s = h.items.get(slot);
        if (plugin.realm(p) < s.realm()) {
            p.sendMessage(Items.text("&cCảnh giới chưa đủ để mua món này. Cần " + plugin.realmName(s.realm())));
            Effects.sound(p.getLocation(), "minecraft:entity.villager.no", 1f, 1f);
            return;
        }
        if (plugin.stones(p) < s.price()) {
            p.sendMessage(Items.text("&cKhông đủ linh thạch."));
            Effects.sound(p.getLocation(), "minecraft:entity.villager.no", 1f, 1f);
            return;
        }
        plugin.addStones(p, -s.price());
        plugin.items().give(p, plugin.items().make(plugin.items().def(s.item()), s.amount()));
        p.sendMessage(Items.text("&aĐã mua " + s.amount() + "x ").append(plugin.items().def(s.item()).name())
                .append(Items.text(" &7(-" + s.price() + " linh thạch, còn " + plugin.stones(p) + ")")));
        Effects.sound(p.getLocation(), "minecraft:entity.experience_orb.pickup", 1f, 1.2f);
        p.getWorld().spawnParticle(Particle.WAX_ON, p.getLocation().add(0, 1, 0), 10, 0.3, 0.4, 0.3, 0.5);
    }

    // ---------- Nhiệm vụ hằng ngày ----------

    private Quest todayQuest(Player p) {
        if (quests.isEmpty()) return null;
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        long today = LocalDate.now().toEpochDay();
        long day = pdc.getOrDefault(qDay, PersistentDataType.LONG, -1L);
        String id = pdc.get(qId, PersistentDataType.STRING);
        Quest q = quests.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (day != today || q == null) {
            q = quests.get(ThreadLocalRandom.current().nextInt(quests.size()));
            pdc.set(qDay, PersistentDataType.LONG, today);
            pdc.set(qId, PersistentDataType.STRING, q.id());
            pdc.set(qProg, PersistentDataType.INTEGER, 0);
            pdc.remove(qDone);
        }
        return q;
    }

    private int progress(Player p) {
        return p.getPersistentDataContainer().getOrDefault(qProg, PersistentDataType.INTEGER, 0);
    }

    /** Gọi từ các sự kiện: type = kill|mine|meditate. */
    void addProgress(Player p, String type, String detail, int amount) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.getOrDefault(qDay, PersistentDataType.LONG, -1L) != LocalDate.now().toEpochDay() || pdc.has(qDone)) return;
        String id = pdc.get(qId, PersistentDataType.STRING);
        Quest q = quests.stream().filter(x -> x.id().equals(id)).findFirst().orElse(null);
        if (q == null || !q.type().equals(type)) return;
        if (q.mob() != null && !q.mob().equals(detail)) return;
        int before = progress(p);
        if (before >= q.amount()) return;
        int now = Math.min(q.amount(), before + amount);
        pdc.set(qProg, PersistentDataType.INTEGER, now);
        if (now >= q.amount()) {
            p.sendMessage(Items.text("&a✔ Nhiệm vụ &e" + q.name() + " &ađã xong! Về Nhiệm Vụ Đường nhận thưởng."));
            Effects.sound(p.getLocation(), "minecraft:entity.player.levelup", 1f, 1.5f);
            p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0);
        } else if (!type.equals("meditate") || now % 30 == 0) {
            p.sendActionBar(Items.text("&aNhiệm vụ: &f" + q.name() + " &7(" + now + "/" + q.amount() + ")"));
        }
    }

    private void openQuest(Player p) {
        Quest q = todayQuest(p);
        QuestHolder h = new QuestHolder();
        Inventory inv = plugin.getServer().createInventory(h, 27, Items.text("&8Nhiệm Vụ Đường - Hằng Ngày"));
        h.inv = inv;
        ItemStack filler = new ItemStack(Material.GREEN_STAINED_GLASS_PANE);
        ItemMeta fm = filler.getItemMeta();
        fm.displayName(Component.empty());
        filler.setItemMeta(fm);
        for (int i = 0; i < 27; i++) inv.setItem(i, filler);
        if (q == null) {
            p.sendMessage(Items.text("&cChưa có nhiệm vụ nào trong npcs.yml."));
            return;
        }
        int prog = progress(p);
        boolean done = p.getPersistentDataContainer().has(qDone);
        double pct = Math.min(1, prog / (double) q.amount());
        int bars = (int) Math.round(pct * 20);

        ItemStack info = new ItemStack(Material.WRITABLE_BOOK);
        ItemMeta m = info.getItemMeta();
        m.displayName(Items.text("&e&l" + q.name()));
        List<Component> lore = new ArrayList<>();
        lore.add(Items.text("&7Tiến độ: &f" + prog + "/" + q.amount()));
        lore.add(Items.text("&8[&a" + "|".repeat(bars) + "&7" + "|".repeat(20 - bars) + "&8] &f" + Math.round(pct * 100) + "%"));
        lore.add(Component.empty());
        lore.add(Items.text("&6Phần thưởng:"));
        if (q.qi() > 0) lore.add(Items.text(" &b+" + (long) q.qi() + " linh khí"));
        if (q.stones() > 0) lore.add(Items.text(" &b+" + q.stones() + " linh thạch"));
        q.items().forEach((id, n) -> {
            Items.Def d = plugin.items().def(id);
            if (d != null) lore.add(Items.text(" &f" + n + "x ").append(d.name()));
        });
        lore.add(Component.empty());
        lore.add(Items.text("&8Nhiệm vụ đổi mới mỗi ngày."));
        m.lore(lore);
        info.setItemMeta(m);
        inv.setItem(11, info);

        ItemStack btn;
        if (done) {
            btn = named(Material.BARRIER, "&7Đã nhận thưởng hôm nay", "&8Mai hãy quay lại.");
        } else if (prog >= q.amount()) {
            btn = named(Material.EMERALD_BLOCK, "&a&l✔ NỘP NHIỆM VỤ", "&eBấm để nhận thưởng!");
            ItemMeta bm = btn.getItemMeta();
            bm.setEnchantmentGlintOverride(true);
            btn.setItemMeta(bm);
        } else {
            btn = named(Material.CLOCK, "&eĐang làm...", "&7Còn " + (q.amount() - prog) + " nữa.");
        }
        inv.setItem(15, btn);
        p.openInventory(inv);
    }

    private static ItemStack named(Material mat, String name, String lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta m = it.getItemMeta();
        m.displayName(Items.text(name));
        m.lore(List.of(Items.text(lore)));
        it.setItemMeta(m);
        return it;
    }

    private void claim(Player p) {
        Quest q = todayQuest(p);
        if (q == null || p.getPersistentDataContainer().has(qDone) || progress(p) < q.amount()) return;
        p.getPersistentDataContainer().set(qDone, PersistentDataType.BOOLEAN, true);
        if (q.qi() > 0) plugin.setQi(p, plugin.qi(p) + q.qi());
        if (q.stones() > 0) plugin.addStones(p, q.stones());
        q.items().forEach((id, n) -> {
            Items.Def d = plugin.items().def(id);
            if (d != null) plugin.items().give(p, plugin.items().make(d, n));
        });
        p.sendMessage(Items.text("&a&lHoàn thành nhiệm vụ! &eĐã nhận thưởng."));
        Location l = p.getLocation().add(0, 1, 0);
        p.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, l, 50, 0.4, 0.6, 0.4, 0.3);
        p.getWorld().spawnParticle(Particle.FIREWORK, l, 20, 0.4, 0.4, 0.4, 0.1);
        Effects.sound(l, "minecraft:ui.toast.challenge_complete", 1f, 1.3f);
        p.closeInventory();
    }

    @EventHandler
    public void onGui(InventoryClickEvent e) {
        InventoryHolder h = e.getView().getTopInventory().getHolder();
        if (!(h instanceof ShopHolder) && !(h instanceof QuestHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (h instanceof ShopHolder sh) {
            buy(p, sh, e.getRawSlot());
        } else if (e.getRawSlot() == 15) {
            claim(p);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder h = e.getView().getTopInventory().getHolder();
        if (h instanceof ShopHolder || h instanceof QuestHolder) e.setCancelled(true);
    }

    // ---------- Theo dõi tiến độ ----------

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        Player k = e.getEntity().getKiller();
        if (k != null && e.getEntity() instanceof Enemy) addProgress(k, "kill", e.getEntityType().name(), 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMine(BlockBreakEvent e) {
        if (e.getPlayer().getGameMode() == GameMode.SURVIVAL && e.getBlock().getType().name().endsWith("_ORE")) {
            addProgress(e.getPlayer(), "mine", e.getBlock().getType().name(), 1);
        }
    }
}
