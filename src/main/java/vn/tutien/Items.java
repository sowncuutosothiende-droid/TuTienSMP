package vn.tutien;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Registry;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SmallFireball;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.io.File;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/** Vật phẩm tu tiên: đọc từ items.yml, xử lý dùng đồ, pháp bảo, luyện đan, rơi đồ. */
final class Items implements Listener {

    record Def(String id, String category, Material material, Component name, List<Component> lore,
               int realm, int model, boolean glint, Color color, int stack, boolean consume, long cooldown,
               ConfigurationSection use, double damage, double speed,
               List<PotionEffect> passive, List<PotionEffect> hitEffects) {}

    record Drop(String item, double chance, int min, int max) {}

    record Recipe(String result, int amount, Map<String, Integer> need) {}

    /** Kho đồ (admin) */
    static final class KhoHolder implements InventoryHolder {
        Inventory inv;
        @Override public Inventory getInventory() { return inv; }
    }

    /** Lò luyện đan */
    static final class AlchemyHolder implements InventoryHolder {
        Inventory inv;
        final double chance;
        AlchemyHolder(double chance) { this.chance = chance; }
        @Override public Inventory getInventory() { return inv; }
    }

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private final TuTienPlugin plugin;
    private final NamespacedKey idKey;
    private final Map<String, Def> defs = new LinkedHashMap<>();
    private final Map<String, List<Drop>> blockDrops = new LinkedHashMap<>();
    private final Map<String, List<Drop>> mobDrops = new LinkedHashMap<>();
    private final List<Drop> bossDrops = new ArrayList<>();
    private final List<Recipe> recipes = new ArrayList<>();

    Items(TuTienPlugin plugin) {
        this.plugin = plugin;
        this.idKey = new NamespacedKey(plugin, "item");
    }

    // ============================ NẠP CẤU HÌNH ============================

    void load() {
        File file = new File(plugin.getDataFolder(), "items.yml");
        if (!file.exists()) plugin.saveResource("items.yml", false);
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file);

        defs.clear();
        blockDrops.clear();
        mobDrops.clear();
        bossDrops.clear();
        recipes.clear();

        ConfigurationSection cats = cfg.getConfigurationSection("categories");
        ConfigurationSection items = cfg.getConfigurationSection("items");
        if (items != null) {
            for (String id : items.getKeys(false)) {
                try {
                    Def d = parse(id, items.getConfigurationSection(id), cats);
                    defs.put(id, d);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Vật phẩm '" + id + "' lỗi: " + ex.getMessage());
                }
            }
        }

        for (Map<?, ?> m : cfg.getMapList("alchemy")) {
            String result = String.valueOf(m.get("result"));
            int amount = m.get("amount") instanceof Number n ? n.intValue() : 1;
            Map<String, Integer> need = new LinkedHashMap<>();
            if (m.get("need") instanceof Map<?, ?> nm) {
                nm.forEach((k, v) -> need.put(String.valueOf(k), ((Number) v).intValue()));
            }
            if (!defs.containsKey(result) || need.keySet().stream().anyMatch(k -> !defs.containsKey(k))) {
                plugin.getLogger().warning("Công thức luyện đan '" + result + "' dùng vật phẩm không tồn tại.");
                continue;
            }
            recipes.add(new Recipe(result, amount, need));
        }

        readDropMap(cfg.getConfigurationSection("drops.blocks"), blockDrops);
        readDropMap(cfg.getConfigurationSection("drops.mobs"), mobDrops);
        bossDrops.addAll(readDrops(cfg.getMapList("drops.boss")));

        plugin.getLogger().info("Đã nạp " + defs.size() + " vật phẩm, " + recipes.size() + " đan phương.");
    }

    private Def parse(String id, ConfigurationSection s, ConfigurationSection cats) {
        if (!id.matches("[a-z0-9_]+")) throw new IllegalArgumentException("id chỉ được dùng a-z, 0-9, _");
        Material mat = Material.matchMaterial(s.getString("material", "PAPER"));
        if (mat == null || !mat.isItem()) throw new IllegalArgumentException("material sai: " + s.getString("material"));

        String category = s.getString("category", "");
        int realm = plugin.realmIndex(s.getString("realm", "0"));
        boolean consume = s.getBoolean("consume", true);
        long cooldown = s.getLong("cooldown", 0);
        double damage = s.getDouble("weapon.damage", 0);
        double speed = s.getDouble("weapon.speed", 0);

        List<Component> lore = new ArrayList<>();
        if (cats != null && cats.contains(category)) lore.add(text(cats.getString(category)));
        lore.add(text("&7Cảnh giới: " + (realm > 0 ? "&e" : "&a") + plugin.realmName(realm)));
        for (String line : s.getStringList("lore")) lore.add(text(line));
        if (damage > 0) lore.add(text("&7Sát thương: &c" + fmt(damage) + " &7| Tốc đánh: &b" + fmt(speed)));
        ConfigurationSection use = s.getConfigurationSection("use");
        if (use != null) {
            if (use.contains("qi")) lore.add(text("&7Linh khí: &b+" + fmt(use.getDouble("qi"))));
            if (use.contains("stones")) lore.add(text("&7Linh thạch: &b+" + use.getInt("stones")));
            lore.add(text(consume ? "&8» Chuột phải để dùng" : "&8» Chuột phải để thi triển"));
        }
        if (cooldown > 0) lore.add(text("&8Hồi: " + duration(cooldown * 1000)));

        Color color = null;
        String hex = s.getString("color");
        if (hex != null) color = Color.fromRGB(Integer.parseInt(hex.replace("#", ""), 16));

        return new Def(id, category, mat, text(s.getString("name", id)), lore, realm,
                s.getInt("model", 0), s.getBoolean("glint", false), color, s.getInt("stack", 0),
                consume, cooldown, use, damage, speed,
                effects(s.getStringList("passive"), 50), effects(s.getStringList("hit-effects"), 0));
    }

    private void readDropMap(ConfigurationSection sec, Map<String, List<Drop>> out) {
        if (sec == null) return;
        for (String key : sec.getKeys(false)) {
            out.put(key.toUpperCase(Locale.ROOT), readDrops(sec.getMapList(key)));
        }
    }

    private List<Drop> readDrops(List<Map<?, ?>> list) {
        List<Drop> drops = new ArrayList<>();
        for (Map<?, ?> m : list) {
            String item = String.valueOf(m.get("item"));
            if (!defs.containsKey(item)) {
                plugin.getLogger().warning("Rơi đồ: không có vật phẩm '" + item + "'");
                continue;
            }
            double chance = m.get("chance") instanceof Number n ? n.doubleValue() : 1;
            int min = 1, max = 1;
            Object amt = m.get("amount");
            if (amt instanceof Number n) min = max = n.intValue();
            else if (amt != null) {
                String[] parts = String.valueOf(amt).split("-");
                min = Integer.parseInt(parts[0].trim());
                max = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : min;
            }
            drops.add(new Drop(item, chance, min, Math.max(min, max)));
        }
        return drops;
    }

    /** "LOẠI:giây:cấp" hoặc (cho passive) "LOẠI:cấp" */
    private List<PotionEffect> effects(List<String> list, int fixedTicks) {
        List<PotionEffect> out = new ArrayList<>();
        for (String raw : list) {
            String[] p = raw.split(":");
            PotionEffectType type = Registry.EFFECT.get(NamespacedKey.minecraft(p[0].trim().toLowerCase(Locale.ROOT)));
            if (type == null) {
                plugin.getLogger().warning("Hiệu ứng không tồn tại: " + p[0]);
                continue;
            }
            int ticks, amp;
            if (fixedTicks > 0) {
                ticks = fixedTicks;
                amp = p.length > 1 ? Integer.parseInt(p[1].trim()) : 0;
            } else {
                ticks = (p.length > 1 ? Integer.parseInt(p[1].trim()) : 10) * 20;
                amp = p.length > 2 ? Integer.parseInt(p[2].trim()) : 0;
            }
            out.add(new PotionEffect(type, ticks, amp, fixedTicks > 0, fixedTicks == 0, true));
        }
        return out;
    }

    // ============================ TIỆN ÍCH ============================

    static Component text(String legacy) {
        return LEGACY.deserialize(legacy).decoration(TextDecoration.ITALIC, false);
    }

    private static String fmt(double v) {
        return v == (long) v ? String.valueOf((long) v) : String.valueOf(v);
    }

    static String duration(long ms) {
        long s = Math.max(0, ms / 1000);
        if (s >= 3600) return (s / 3600) + " giờ " + (s % 3600 / 60) + " phút";
        if (s >= 60) return (s / 60) + " phút " + (s % 60) + " giây";
        return s + " giây";
    }

    private static void say(Player p, String legacy) {
        p.sendMessage(text(legacy));
    }

    Collection<Def> all() { return defs.values(); }

    Def def(String id) { return defs.get(id); }

    Def def(ItemStack it) {
        if (it == null || it.getType().isAir() || !it.hasItemMeta()) return null;
        String id = it.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
        return id == null ? null : defs.get(id);
    }

    ItemStack make(Def d, int amount) {
        ItemStack it = new ItemStack(d.material(), Math.max(1, amount));
        ItemMeta m = it.getItemMeta();
        m.displayName(d.name());
        m.lore(d.lore());
        m.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, d.id());
        if (d.model() > 0) m.setCustomModelData(d.model());
        if (plugin.getConfig().getBoolean("use-item-model", false)) {
            m.setItemModel(new NamespacedKey("tutien", d.id()));
        }
        if (d.glint()) m.setEnchantmentGlintOverride(true);
        if (d.stack() > 0) m.setMaxStackSize(Math.min(99, d.stack()));
        if (m instanceof PotionMeta pm && d.color() != null) pm.setColor(d.color());
        if (d.damage() > 0) {
            m.addAttributeModifier(Attribute.ATTACK_DAMAGE, new AttributeModifier(
                    new NamespacedKey(plugin, "dmg_" + d.id()), d.damage() - 1,
                    AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            if (d.speed() > 0) {
                m.addAttributeModifier(Attribute.ATTACK_SPEED, new AttributeModifier(
                        new NamespacedKey(plugin, "spd_" + d.id()), d.speed() - 4,
                        AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.MAINHAND));
            }
        }
        if (d.material().getMaxDurability() > 0) m.setUnbreakable(true);
        m.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ADDITIONAL_TOOLTIP);
        it.setItemMeta(m);
        return it;
    }

    void give(Player p, ItemStack it) {
        p.getInventory().addItem(it).values()
                .forEach(left -> p.getWorld().dropItemNaturally(p.getLocation(), left));
    }

    private int count(Player p, String id) {
        int n = 0;
        for (ItemStack it : p.getInventory().getStorageContents()) {
            Def d = def(it);
            if (d != null && d.id().equals(id)) n += it.getAmount();
        }
        return n;
    }

    private void take(Player p, String id, int amount) {
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (ItemStack it : contents) {
            if (amount <= 0) break;
            Def d = def(it);
            if (d == null || !d.id().equals(id)) continue;
            int t = Math.min(amount, it.getAmount());
            it.setAmount(it.getAmount() - t);
            amount -= t;
        }
        p.getInventory().setStorageContents(contents);
    }

    private NamespacedKey cdKey(String id) {
        return new NamespacedKey(plugin, "cd_" + id);
    }

    // ============================ DÙNG VẬT PHẨM ============================

    private void use(Player p, Def d) {
        if (plugin.realm(p) < d.realm()) {
            say(p, "&cCảnh giới chưa đủ! Cần &e" + plugin.realmName(d.realm())
                    + "&c, bạn đang ở &e" + plugin.realmName(plugin.realm(p)) + "&c.");
            return;
        }
        ConfigurationSection u = d.use();

        if (u.contains("alchemy")) {
            openAlchemy(p, u.getDouble("alchemy"));
            return;
        }

        PersistentDataContainer pdc = p.getPersistentDataContainer();
        long now = System.currentTimeMillis();
        long ready = pdc.getOrDefault(cdKey(d.id()), PersistentDataType.LONG, 0L);
        if (ready > now) {
            say(p, "&cCòn hồi: " + duration(ready - now + 999));
            return;
        }

        if (!apply(p, d, u)) return;
        plugin.effects().itemUse(p, d.category());

        if (d.cooldown() > 0) pdc.set(cdKey(d.id()), PersistentDataType.LONG, now + d.cooldown() * 1000);
        if (d.consume()) {
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (def(hand) == d) hand.setAmount(hand.getAmount() - 1);
        }
    }

    /** Thực hiện các hành động. Trả về false nếu không dùng được (không tốn đồ). */
    private boolean apply(Player p, Def d, ConfigurationSection u) {
        // --- Kiểm tra điều kiện trước ---
        LivingEntity target = null;
        if (u.contains("lightning") || "target".equalsIgnoreCase(u.getString("aoe.at"))) {
            if (!(p.getTargetEntity(24) instanceof LivingEntity le)) {
                say(p, "&cKhông có mục tiêu trong tầm 24 khối.");
                return false;
            }
            target = le;
        }
        if (u.contains("breakthrough") && plugin.pillBonus(p) >= u.getDouble("breakthrough")) {
            say(p, "&cDược lực đột phá trong người vẫn còn, chưa thể dùng thêm.");
            return false;
        }
        String learn = u.getString("learn");
        if (learn != null && plugin.hasSkill(p, learn)) {
            say(p, "&eBạn đã lĩnh ngộ chiêu này rồi.");
            return false;
        }

        // --- Thực hiện ---
        if (u.contains("qi")) {
            plugin.setQi(p, plugin.qi(p) + u.getDouble("qi"));
            p.sendActionBar(text("&b+" + fmt(u.getDouble("qi")) + " linh khí"));
        }
        if (u.contains("heal")) {
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            double cap = max == null ? 20 : max.getValue();
            double amount = "full".equalsIgnoreCase(u.getString("heal")) ? cap : u.getDouble("heal");
            p.setHealth(Math.min(cap, p.getHealth() + amount));
        }
        if (u.contains("stones")) {
            plugin.addStones(p, u.getInt("stones"));
            say(p, "&aNhận &b" + u.getInt("stones") + " &alinh thạch. Hiện có: &b" + plugin.stones(p));
        }
        for (PotionEffect e : effects(u.getStringList("effects"), 0)) p.addPotionEffect(e);
        if (u.contains("breakthrough")) {
            plugin.setPillBonus(p, u.getDouble("breakthrough"));
            say(p, "&dDược lực thấm vào kinh mạch: +" + Math.round(u.getDouble("breakthrough") * 100)
                    + "% tỉ lệ đột phá lần tới.");
        }
        if (learn != null) {
            plugin.learnSkill(p, learn);
            say(p, "&aBạn đã lĩnh ngộ chiêu &e" + learn + "&a! Dùng: /tutien chieu " + learn);
        }
        if (u.contains("boost")) {
            double mult = u.getDouble("boost.multiplier", 2);
            long secs = u.getLong("boost.seconds", 600);
            plugin.setBoost(p, mult, secs);
            say(p, "&aTốc độ đả tọa x" + fmt(mult) + " trong " + duration(secs * 1000) + ".");
        }
        int balls = u.getInt("fireball", 0);
        for (int i = 0; i < balls; i++) {
            Vector dir = p.getLocation().getDirection().add(new Vector(
                    rnd(0.08), rnd(0.08), rnd(0.08))).normalize();
            SmallFireball ball = p.launchProjectile(SmallFireball.class, dir);
            ball.setIsIncendiary(false);
        }
        if (u.contains("lightning") && target != null) {
            target.getWorld().strikeLightningEffect(target.getLocation());
            target.damage(u.getDouble("lightning"), p);
        }
        ConfigurationSection aoe = u.getConfigurationSection("aoe");
        if (aoe != null) aoe(p, aoe, target);

        String sound = u.getString("sound");
        if (sound != null) p.getWorld().playSound(p.getLocation(), sound, 1f, 1f);
        String msg = u.getString("message");
        if (msg != null) say(p, msg);

        ConfigurationSection risk = u.getConfigurationSection("risk");
        if (risk != null && ThreadLocalRandom.current().nextDouble() < risk.getDouble("chance")) {
            p.damage(risk.getDouble("damage", 4));
            p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation().add(0, 1, 0), 20, 0.3, 0.5, 0.3, 0.02);
            say(p, "&4Linh lực nghịch hành, bạn bị phản phệ!");
        }
        return true;
    }

    private static double rnd(double r) {
        return ThreadLocalRandom.current().nextDouble(-r, r);
    }

    private void aoe(Player p, ConfigurationSection a, LivingEntity target) {
        Location center = target != null && "target".equalsIgnoreCase(a.getString("at"))
                ? target.getLocation() : p.getLocation();
        double r = a.getDouble("radius", 5);
        double damage = a.getDouble("damage", 0);
        int fire = a.getInt("fire", 0);
        double push = a.getDouble("push", 0);
        List<PotionEffect> effects = effects(a.getStringList("effects"), 0);

        String particle = a.getString("particle");
        if (particle != null) {
            try {
                center.getWorld().spawnParticle(Particle.valueOf(particle.toUpperCase(Locale.ROOT)),
                        center.clone().add(0, 1, 0), (int) (r * 12), r / 2, 0.6, r / 2, 0.02);
            } catch (Exception ignored) {
                // hạt cần dữ liệu thêm hoặc sai tên: bỏ qua
            }
        }

        for (Entity en : center.getWorld().getNearbyEntities(center, r, r, r)) {
            if (!(en instanceof LivingEntity le) || en.equals(p)) continue;
            if (!(en instanceof Enemy) && !en.equals(target)) continue; // chỉ đánh yêu thú hoặc mục tiêu chỉ định
            if (damage > 0) le.damage(damage, p);
            if (fire > 0) le.setFireTicks(fire * 20);
            for (PotionEffect e : effects) le.addPotionEffect(e);
            if (push > 0) {
                Vector v = le.getLocation().toVector().subtract(p.getLocation().toVector());
                if (v.lengthSquared() < 0.01) v = p.getLocation().getDirection();
                le.setVelocity(v.setY(0).normalize().multiply(push).setY(0.45));
            }
        }
    }

    // ============================ LUYỆN ĐAN ============================

    private void openAlchemy(Player p, double chance) {
        AlchemyHolder holder = new AlchemyHolder(chance);
        int size = Math.min(54, Math.max(9, (recipes.size() + 8) / 9 * 9));
        Inventory inv = plugin.getServer().createInventory(holder, size,
                text("&8Luyện Đan &7(thành đan " + Math.round(chance * 100) + "%)"));
        holder.inv = inv;
        for (int i = 0; i < recipes.size() && i < size; i++) inv.setItem(i, recipeIcon(p, recipes.get(i)));
        p.openInventory(inv);
        p.playSound(p.getLocation(), "minecraft:block.brewing_stand.brew", 1f, 1f);
    }

    private ItemStack recipeIcon(Player p, Recipe r) {
        ItemStack icon = make(defs.get(r.result()), r.amount());
        ItemMeta m = icon.getItemMeta();
        List<Component> lore = new ArrayList<>();
        lore.add(text("&7Nguyên liệu:"));
        boolean ok = true;
        for (Map.Entry<String, Integer> e : r.need().entrySet()) {
            int have = count(p, e.getKey());
            boolean enough = have >= e.getValue();
            ok &= enough;
            lore.add(text((enough ? " &a✔ " : " &c✘ ") + "&f" + e.getValue() + "x " +
                    LEGACY.serialize(defs.get(e.getKey()).name()) + " &7(có " + have + ")"));
        }
        lore.add(Component.empty());
        lore.add(text(ok ? "&e» Bấm để luyện đan" : "&c» Chưa đủ nguyên liệu"));
        m.lore(lore);
        icon.setItemMeta(m);
        return icon;
    }

    private void brew(Player p, AlchemyHolder h, int slot) {
        if (slot < 0 || slot >= recipes.size()) return;
        Recipe r = recipes.get(slot);
        for (Map.Entry<String, Integer> e : r.need().entrySet()) {
            if (count(p, e.getKey()) < e.getValue()) {
                say(p, "&cChưa đủ nguyên liệu.");
                return;
            }
        }
        r.need().forEach((id, n) -> take(p, id, n));
        if (ThreadLocalRandom.current().nextDouble() < h.chance) {
            give(p, make(defs.get(r.result()), r.amount()));
            p.playSound(p.getLocation(), "minecraft:block.anvil.use", 0.6f, 1.6f);
            say(p, "&aĐan thành! Nhận " + r.amount() + "x " + LEGACY.serialize(defs.get(r.result()).name()));
        } else {
            p.getWorld().spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1, 0), 30, 0.4, 0.4, 0.4, 0.02);
            p.playSound(p.getLocation(), "minecraft:entity.generic.explode", 0.5f, 1.4f);
            say(p, "&cNổ lò! Nguyên liệu hóa thành tro bụi.");
        }
        for (int i = 0; i < recipes.size() && i < h.inv.getSize(); i++) h.inv.setItem(i, recipeIcon(p, recipes.get(i)));
    }

    // ============================ KHO ĐỒ (ADMIN) ============================

    void openKho(Player p) {
        KhoHolder holder = new KhoHolder();
        Inventory inv = plugin.getServer().createInventory(holder, 54, text("&8Kho Vật Phẩm Tu Tiên"));
        holder.inv = inv;
        int i = 0;
        for (Def d : defs.values()) {
            if (i >= 54) break;
            inv.setItem(i++, make(d, 1));
        }
        p.openInventory(inv);
    }

    @EventHandler
    public void onGuiClick(InventoryClickEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (!(holder instanceof KhoHolder) && !(holder instanceof AlchemyHolder)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (holder instanceof AlchemyHolder h) {
            brew(p, h, e.getRawSlot());
        } else {
            Def d = def(e.getCurrentItem());
            if (d == null || !p.hasPermission("tutien.admin")) return;
            int amount = e.isShiftClick() ? d.material().getMaxStackSize() : 1;
            if (d.stack() > 0) amount = Math.min(amount, d.stack());
            give(p, make(d, amount));
        }
    }

    @EventHandler
    public void onGuiDrag(InventoryDragEvent e) {
        InventoryHolder holder = e.getView().getTopInventory().getHolder();
        if (holder instanceof KhoHolder || holder instanceof AlchemyHolder) e.setCancelled(true);
    }

    // ============================ SỰ KIỆN ============================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Def d = def(e.getItem());
        if (d == null || d.use() == null) return;
        // Không cho đồ tu tiên thực hiện hành vi vanilla (uống, đặt block, ném...)
        e.setUseItemInHand(Event.Result.DENY);
        Block b = e.getClickedBlock();
        if (b != null && b.getType().isInteractable() && !e.getPlayer().isSneaking()) return; // mở cửa, rương...
        e.setUseInteractedBlock(Event.Result.DENY);
        if (e.getHand() != EquipmentSlot.HAND) return;
        use(e.getPlayer(), d);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteractEntity(PlayerInteractEntityEvent e) {
        ItemStack it = e.getHand() == EquipmentSlot.HAND
                ? e.getPlayer().getInventory().getItemInMainHand()
                : e.getPlayer().getInventory().getItemInOffHand();
        Def d = def(it);
        if (d == null || d.use() == null) return;
        e.setCancelled(true);
        if (e.getHand() == EquipmentSlot.HAND) use(e.getPlayer(), d);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent e) {
        if (def(e.getItem()) != null) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (def(e.getItemInHand()) != null) e.setCancelled(true);
    }

    @EventHandler
    public void onCraft(PrepareItemCraftEvent e) {
        for (ItemStack it : e.getInventory().getMatrix()) {
            if (def(it) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    /** Pháp bảo: kiểm tra cảnh giới khi chém. */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p)) return;
        Def d = def(p.getInventory().getItemInMainHand());
        if (d == null || d.damage() <= 0) return;
        if (plugin.realm(p) < d.realm()) {
            e.setDamage(1);
            p.sendActionBar(text("&cPháp bảo không nhận chủ! Cần cảnh giới " + plugin.realmName(d.realm())));
            return;
        }
        if (e.getEntity() instanceof LivingEntity victim) {
            for (PotionEffect eff : d.hitEffects()) victim.addPotionEffect(eff);
            plugin.effects().weaponHit(victim, Effects.color(d.realm()));
        }
    }

    /** Gọi mỗi giây: hiệu ứng bị động của pháp bảo trên tay. */
    void tickPassive() {
        for (Player p : plugin.getServer().getOnlinePlayers()) {
            passive(p, p.getInventory().getItemInMainHand());
            passive(p, p.getInventory().getItemInOffHand());
        }
    }

    private void passive(Player p, ItemStack it) {
        Def d = def(it);
        if (d == null || d.passive().isEmpty() || plugin.realm(p) < d.realm()) return;
        for (PotionEffect eff : d.passive()) p.addPotionEffect(eff);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() != GameMode.SURVIVAL) return;
        Block b = e.getBlock();
        if (b.getBlockData() instanceof Ageable age && age.getAge() < age.getMaximumAge()) return; // cây chưa chín
        String name = b.getType().name();
        if (name.endsWith("_ORE") && p.getInventory().getItemInMainHand().containsEnchantment(Enchantment.SILK_TOUCH)) return;
        Location loc = b.getLocation().add(0.5, 0.5, 0.5);
        for (Drop drop : matching(blockDrops, name, true)) roll(drop, loc, null);
    }

    @EventHandler
    public void onKill(EntityDeathEvent e) {
        if (e.getEntity().getKiller() == null) return;
        List<ItemStack> out = new ArrayList<>();
        if (plugin.isBoss(e.getEntity())) {
            for (Drop drop : bossDrops) roll(drop, null, out);
        } else {
            boolean hostile = e.getEntity() instanceof Enemy;
            for (Drop drop : matching(mobDrops, e.getEntityType().name(), hostile)) roll(drop, null, out);
        }
        e.getDrops().addAll(out);
    }

    private List<Drop> matching(Map<String, List<Drop>> table, String name, boolean allowWildcard) {
        List<Drop> out = new ArrayList<>();
        for (Map.Entry<String, List<Drop>> en : table.entrySet()) {
            String key = en.getKey();
            boolean match;
            if (key.equals(name)) match = true;
            else if (!key.contains("*") || !allowWildcard) match = false;
            else match = name.matches(key.replace("*", ".*"));
            if (match) out.addAll(en.getValue());
        }
        return out;
    }

    private void roll(Drop drop, Location at, List<ItemStack> into) {
        ThreadLocalRandom rng = ThreadLocalRandom.current();
        if (rng.nextDouble() >= drop.chance()) return;
        ItemStack it = make(defs.get(drop.item()), rng.nextInt(drop.min(), drop.max() + 1));
        if (into != null) into.add(it);
        else at.getWorld().dropItemNaturally(at, it);
    }

    /** Dùng khi tin nhắn cần tên vật phẩm. */
    Component name(String id) {
        Def d = defs.get(id);
        return d == null ? Component.text(id, NamedTextColor.WHITE) : d.name();
    }
}
