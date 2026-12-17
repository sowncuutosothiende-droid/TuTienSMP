package vn.tutien;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.util.ArrayList;
import java.util.List;

/** Sách "Tu Tiên Nhập Môn": tặng khi vào server lần đầu, lệnh trong sách bấm được. */
final class Guide {

    private final TuTienPlugin plugin;

    Guide(TuTienPlugin plugin) {
        this.plugin = plugin;
    }

    private static Component t(String legacy) {
        return Items.text(legacy);
    }

    /** Một dòng lệnh bấm được: chữ xanh, rê chuột xem giải thích. */
    private static Component cmd(String command, String label) {
        return t("&1▸ " + label).clickEvent(ClickEvent.runCommand(command))
                .hoverEvent(HoverEvent.showText(t("&eBấm để chạy: &f" + command)));
    }

    /** Lệnh cần thêm tham số: bấm để điền sẵn vào ô chat. */
    private static Component suggest(String command, String label) {
        return t("&1▸ " + label).clickEvent(ClickEvent.suggestCommand(command))
                .hoverEvent(HoverEvent.showText(t("&eBấm để điền: &f" + command)));
    }

    private static Component page(Component... lines) {
        TextComponent.Builder b = Component.text();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) b.append(Component.newline());
            b.append(lines[i]);
        }
        return b.build();
    }

    ItemStack book() {
        ItemStack it = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta m = (BookMeta) it.getItemMeta();
        m.title(t("Tu Tiên Nhập Môn"));
        m.author(t("Tàng Kinh Các"));

        List<Component> pages = new ArrayList<>();

        pages.add(page(
                t("&5&l   TU TIÊN SMP"),
                t("&8━━━━━━━━━━━━━"),
                t("&0Chào đạo hữu!"),
                t("&0Thế giới này linh"),
                t("&0khí dồi dào, ai tu"),
                t("&0luyện cũng có thể"),
                t("&0thành tiên."),
                Component.empty(),
                t("&8Lệnh tắt: &0/tt"),
                t("&8Lệnh xanh trong sách"),
                t("&8bấm vào là chạy."),
                Component.empty(),
                t("&8Lật trang để đọc ›")));

        pages.add(page(
                t("&4&lI. TU LUYỆN"),
                Component.empty(),
                cmd("/tt toa", "Đả tọa (bật/tắt)"),
                t("&0 Ngồi yên nhận linh"),
                t("&0 khí mỗi giây. Đi"),
                t("&0 lại hoặc bị đánh"),
                t("&0 sẽ ngắt."),
                Component.empty(),
                t("&0Giết quái cũng được"),
                t("&0linh khí."),
                Component.empty(),
                cmd("/tt check", "Kiểm tra tu vi"),
                cmd("/tt", "Xem nhanh")));

        // Trang cảnh giới lấy từ config
        TextComponent.Builder realms = Component.text().append(t("&4&lII. CẢNH GIỚI"));
        int n = plugin.realmCount();
        for (int i = 0; i < n && i < 12; i++) {
            realms.append(Component.newline()).append(t("&8" + i + ". &0" + plugin.realmName(i)));
        }
        pages.add(realms.build());

        pages.add(page(
                t("&4&lIII. ĐỘT PHÁ"),
                Component.empty(),
                t("&0Đủ linh khí thì độ"),
                t("&0kiếp lên cảnh giới"),
                t("&0mới, thêm máu và"),
                t("&0mở chiêu thức."),
                t("&0Thất bại: mất một"),
                t("&0phần linh khí và"),
                t("&0bị thương."),
                Component.empty(),
                cmd("/tt dotpha", "Đột phá"),
                cmd("/tt phithang", "Phi thăng (Chân Tiên)"),
                t("&8Uống Độ Kiếp Đan để"),
                t("&8tăng tỉ lệ.")));

        pages.add(page(
                t("&4&lIV. CHIÊU THỨC"),
                t("&8(tốn linh khí)"),
                cmd("/tt chieu khinhcong", "Khinh Công"),
                t("&8  Luyện Khí"),
                cmd("/tt chieu hoacau", "Hỏa Cầu"),
                t("&8  Luyện Khí"),
                cmd("/tt chieu hoixuan", "Hồi Xuân"),
                t("&8  Trúc Cơ"),
                cmd("/tt chieu loiphap", "Lôi Pháp"),
                t("&8  Kim Đan"),
                Component.empty(),
                t(plugin.getConfig().getBoolean("skills-need-book", false)
                        ? "&4Cần học bí tịch!" : "&8Bí tịch rơi từ boss.")));

        pages.add(page(
                t("&4&lV. LINH THẠCH"),
                Component.empty(),
                t("&0Tiền tệ tu tiên. Có"),
                t("&0từ đào quặng, giết"),
                t("&0quái, trảm boss."),
                Component.empty(),
                t("&0Mua đan dược:"),
                cmd("/tt mua tukhi", "Tụ Khí Đan (10)"),
                cmd("/tt mua hoihuyet", "Hồi Xuân Đan (5)"),
                cmd("/tt mua dokiep", "Độ Kiếp Đan (30)"),
                Component.empty(),
                cmd("/tt top", "Bảng xếp hạng")));

        pages.add(page(
                t("&4&lVI. VẬT PHẨM"),
                Component.empty(),
                t("&0Chuột phải để dùng"),
                t("&0đan, phù, linh thạch,"),
                t("&0pháp bảo..."),
                Component.empty(),
                t("&0Mỗi món cần đủ cảnh"),
                t("&0giới (xem dòng mô tả)."),
                Component.empty(),
                t("&0Cắt cỏ, hái nấm, đào"),
                t("&0quặng để nhặt linh"),
                t("&0thảo. Dùng Đan Lô"),
                t("&0để luyện đan.")));

        pages.add(page(
                t("&4&lVII. TÔNG MÔN"),
                Component.empty(),
                suggest("/tongmon tao ", "Lập tông (20 l.thạch)"),
                suggest("/tongmon moi ", "Mời đệ tử"),
                cmd("/tongmon vao", "Nhận lời mời"),
                cmd("/tongmon info", "Thông tin"),
                cmd("/tongmon roi", "Rời / giải tán"),
                Component.empty(),
                t("&0Đồng môn không thể"),
                t("&0đánh nhau."),
                Component.empty(),
                cmd("/tt sach", "Lấy lại sách này")));

        pages.add(page(
                t("&4&lVIII. GIANG HỒ"),
                Component.empty(),
                t("&1NPC: &0chuột phải vào"),
                t("&0Đan Các, Tàng Kinh"),
                t("&0Các để mua đồ;"),
                t("&0Nhiệm Vụ Đường giao"),
                t("&0việc mỗi ngày."),
                Component.empty(),
                t("&1Sự kiện: &0Linh Khí"),
                t("&0Triều (x2), Yêu Thú"),
                t("&0Triều, Boss xâm lấn,"),
                t("&0Thiên Tài Địa Bảo."),
                t("&8Boss chia thưởng theo"),
                t("&8% sát thương.")));

        m.addPages(pages.toArray(new Component[0]));
        it.setItemMeta(m);
        return it;
    }
}
