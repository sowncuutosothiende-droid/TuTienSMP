package vn.tutien;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Tông môn: lưu trong tongmon.yml */
final class Sects implements CommandExecutor, Listener {

    private static final int CREATE_COST = 20;

    private final TuTienPlugin plugin;
    private final File file;
    private final YamlConfiguration data;
    private final Map<UUID, String> invites = new HashMap<>();

    Sects(TuTienPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "tongmon.yml");
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Không lưu được tongmon.yml: " + e.getMessage());
        }
    }

    private String sectOf(UUID id) {
        ConfigurationSection all = data.getConfigurationSection("sects");
        if (all == null) return null;
        for (String name : all.getKeys(false)) {
            if (all.getStringList(name + ".members").contains(id.toString())) return name;
        }
        return null;
    }

    private static void say(CommandSender to, String text) {
        to.sendMessage(Component.text(text, NamedTextColor.YELLOW));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) return true;
        String sub = args.length > 0 ? args[0].toLowerCase() : "info";
        String mine = sectOf(p.getUniqueId());

        switch (sub) {
            case "tao" -> {
                if (mine != null) say(p, "Bạn đã ở trong tông môn " + mine + ".");
                else if (args.length < 2 || !args[1].matches("[\\p{L}0-9_]{3,16}"))
                    say(p, "Dùng: /tongmon tao <tên 3-16 ký tự, không dấu cách>");
                else if (data.contains("sects." + args[1])) say(p, "Tên đã tồn tại.");
                else if (plugin.stones(p) < CREATE_COST) say(p, "Cần " + CREATE_COST + " linh thạch.");
                else {
                    plugin.addStones(p, -CREATE_COST);
                    data.set("sects." + args[1] + ".leader", p.getUniqueId().toString());
                    data.set("sects." + args[1] + ".members", List.of(p.getUniqueId().toString()));
                    save();
                    say(p, "Đã khai tông lập phái: " + args[1]);
                }
            }
            case "moi" -> {
                Player target = args.length > 1 ? plugin.getServer().getPlayerExact(args[1]) : null;
                if (mine == null || !p.getUniqueId().toString().equals(data.getString("sects." + mine + ".leader")))
                    say(p, "Chỉ tông chủ được mời.");
                else if (target == null) say(p, "Người chơi không online.");
                else if (sectOf(target.getUniqueId()) != null) say(p, "Người này đã có tông môn.");
                else {
                    invites.put(target.getUniqueId(), mine);
                    say(p, "Đã gửi lời mời.");
                    say(target, "Bạn được mời vào " + mine + ". Gõ /tongmon vao");
                }
            }
            case "vao" -> {
                String invited = invites.remove(p.getUniqueId());
                if (mine != null || invited == null || !data.contains("sects." + invited))
                    say(p, "Không có lời mời hợp lệ.");
                else {
                    List<String> members = data.getStringList("sects." + invited + ".members");
                    members.add(p.getUniqueId().toString());
                    data.set("sects." + invited + ".members", members);
                    save();
                    say(p, "Đã gia nhập " + invited);
                }
            }
            case "roi" -> {
                if (mine == null) say(p, "Bạn chưa có tông môn.");
                else if (p.getUniqueId().toString().equals(data.getString("sects." + mine + ".leader"))) {
                    data.set("sects." + mine, null);
                    save();
                    say(p, "Tông môn đã giải tán.");
                } else {
                    List<String> members = data.getStringList("sects." + mine + ".members");
                    members.remove(p.getUniqueId().toString());
                    data.set("sects." + mine + ".members", members);
                    save();
                    say(p, "Đã rời tông môn.");
                }
            }
            case "info" -> say(p, mine == null ? "Bạn là tán tu. Dùng /tongmon tao <tên>"
                    : "Tông môn: " + mine + " | " + data.getStringList("sects." + mine + ".members").size() + " đệ tử");
            default -> say(p, "/tongmon tao|moi|vao|roi|info");
        }
        return true;
    }

    // Đồng môn không đánh nhau được
    @EventHandler(ignoreCancelled = true)
    public void onFriendlyFire(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player victim)) return;
        Object source = e.getDamager() instanceof Projectile pr ? pr.getShooter() : e.getDamager();
        if (!(source instanceof Player attacker) || attacker.equals(victim)) return;
        String sect = sectOf(attacker.getUniqueId());
        if (sect != null && sect.equals(sectOf(victim.getUniqueId()))) e.setCancelled(true);
    }
}
