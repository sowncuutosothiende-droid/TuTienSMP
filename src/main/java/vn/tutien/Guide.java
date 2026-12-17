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

    /** Tăng số này mỗi khi sửa nội dung sách: người chơi sẽ được tặng bản mới khi vào server. */
    static final int VERSION = 2;

    /** Dòng mục lục: bấm để lật tới trang. */
    private static Component go(int page, String label) {
        return t("&1" + label).clickEvent(ClickEvent.changePage(page))
                .hoverEvent(HoverEvent.showText(t("&eBấm để tới trang " + page)));
    }

    ItemStack book() {
        ItemStack it = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta m = (BookMeta) it.getItemMeta();
        m.title(t("Tu Tiên Nhập Môn"));
        m.author(t("Tàng Kinh Các"));

        List<Component> pages = new ArrayList<>();

        // 1. Bìa
        pages.add(page(
                t("&5&l   TU TIÊN SMP"),
                t("&8━━━━━━━━━━━━━"),
                t("&0Chào đạo hữu!"),
                t("&0Thế giới này linh"),
                t("&0khí dồi dào, ai tu"),
                t("&0luyện cũng có thể"),
                t("&0phi thăng thành tiên."),
                Component.empty(),
                t("&8Lệnh tắt: &0/tt"),
                t("&8Dòng &1xanh &8bấm được."),
                Component.empty(),
                t("&8Lật trang xem mục lục ›"),
                t("&8Bản " + VERSION)));

        // 2. Mục lục
        pages.add(page(
                t("&4&lMỤC LỤC"),
                go(3, "I. Tu luyện"),
                go(4, "II. Cảnh giới"),
                go(5, "III. Đột phá"),
                go(6, "IV. Phi thăng"),
                go(7, "V. Chiêu thức"),
                go(8, "VI. Linh thạch"),
                go(9, "VII. Vật phẩm"),
                go(10, "VIII. Luyện đan"),
                go(11, "IX. Boss"),
                go(12, "X. Sự kiện"),
                go(13, "XI. NPC"),
                go(14, "XII. Tông môn"),
                go(15, "XIII. Lệnh nhanh")));

        // 3. Tu luyện
        pages.add(page(
                t("&4&lI. TU LUYỆN"),
                cmd("/tt toa", "Đả tọa (bật/tắt)"),
                t("&0 Ngồi yên nhận linh"),
                t("&0 khí mỗi giây. Đi"),
                t("&0 lại, bị đánh: ngắt."),
                t("&0Giết quái cũng có"),
                t("&0linh khí (đốm sáng"),
                t("&0bay về người)."),
                t("&0Linh căn &5Thiên&0: x2."),
                t("&0Ngọc Giản: x2 tốc độ."),
                Component.empty(),
                cmd("/tt check", "Kiểm tra tu vi"),
                cmd("/tt top", "Bảng xếp hạng")));

        // 4. Cảnh giới (lấy từ config)
        TextComponent.Builder realms = Component.text().append(t("&4&lII. CẢNH GIỚI"));
        int n = plugin.realmCount();
        for (int i = 0; i < n && i < 12; i++) {
            realms.append(Component.newline()).append(t("&8" + i + ". &0" + plugin.realmName(i)));
        }
        if (n < 13) realms.append(Component.newline()).append(t("&6✦ Tiên Nhân"));
        pages.add(realms.build());

        // 5. Đột phá & thiên kiếp
        pages.add(page(
                t("&4&lIII. ĐỘT PHÁ"),
                t("&0Đủ linh khí thì độ"),
                t("&0thiên kiếp: &53-9 đạo"),
                t("&5lôi &0tùy cảnh giới."),
                t("&0Thành công: thêm máu,"),
                t("&0mở chiêu, có hào quang"),
                t("&0(từ Kim Đan)."),
                t("&0Thất bại: mất linh khí"),
                t("&0và bị thương."),
                t("&8Độ Kiếp Đan, Trúc Cơ"),
                t("&8Đan: tăng tỉ lệ."),
                Component.empty(),
                cmd("/tt dotpha", "Độ kiếp đột phá")));

        // 6. Phi thăng
        pages.add(page(
                t("&4&lIV. PHI THĂNG"),
                t("&0Đạt &6" + plugin.realmName(n - 1) + "&0 và"),
                t("&0có &b" + (long) plugin.getConfig().getDouble("ascension.cost", 3000000) + "&0 linh khí."),
                Component.empty(),
                t("&0Tiên môn mở ra, bạn"),
                t("&0bay lên trời, hóa"),
                t("&0thành &6Tiên Nhân&0:"),
                t("&0 - Bay khi sinh tồn"),
                t("&0 - Thêm máu"),
                t("&0 - Vầng hào quang"),
                Component.empty(),
                cmd("/tt phithang", "Phi thăng")));

        // 7. Chiêu thức
        pages.add(page(
                t("&4&lV. CHIÊU THỨC"),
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
                        ? "&4Cần học bí tịch!" : "&8Bí tịch: Tàng Kinh Các.")));

        // 8. Linh thạch
        pages.add(page(
                t("&4&lVI. LINH THẠCH"),
                t("&0Tiền tệ tu tiên. Có"),
                t("&0từ đào quặng, giết"),
                t("&0quái, boss, nhiệm vụ,"),
                t("&0lệnh bài mỗi ngày."),
                Component.empty(),
                t("&0Mua nhanh:"),
                cmd("/tt mua tukhi", "Tụ Khí Đan (10)"),
                cmd("/tt mua hoihuyet", "Hồi Xuân Đan (5)"),
                cmd("/tt mua dokiep", "Độ Kiếp Đan (30)"),
                Component.empty(),
                t("&8Nhiều món hơn ở NPC"),
                t("&8Đan Các.")));

        // 9. Vật phẩm
        pages.add(page(
                t("&4&lVII. VẬT PHẨM"),
                t("&0Chuột phải để dùng."),
                t("&0Cần đủ cảnh giới."),
                t("&b◆ &0Linh thạch: linh khí"),
                t("&d◆ &0Đan dược: hồi, buff"),
                t("&e◆ &0Phù chú: sét, lửa..."),
                t("&5◆ &0Bí tịch: học chiêu"),
                t("&6◆ &0Pháp bảo: kiếm,"),
                t("&0   hồ lô, tháp..."),
                t("&3◆ &0Lệnh bài: lương"),
                t("&0   linh thạch mỗi ngày"),
                t("&a◆ &0Linh thảo: nguyên"),
                t("&0   liệu luyện đan")));

        // 10. Luyện đan
        pages.add(page(
                t("&4&lVIII. LUYỆN ĐAN"),
                t("&0Cầm &8Đan Lô &0chuột"),
                t("&0phải để mở lò, bấm"),
                t("&0vào đan muốn luyện."),
                t("&0Thất bại: nổ lò, mất"),
                t("&0nguyên liệu."),
                Component.empty(),
                t("&0Linh thảo có ở:"),
                t("&0 - Cắt cỏ, hoa sen"),
                t("&0 - Hái nấm"),
                t("&0 - Cà rốt/khoai chín"),
                t("&0 - Đào quặng"),
                t("&0 - Giết quái, boss")));

        // 11. Boss
        TextComponent.Builder boss = Component.text().append(t("&4&lIX. BOSS"));
        for (String name : plugin.bosses().names()) {
            boss.append(Component.newline()).append(t("&4☠ &0" + name));
        }
        boss.append(Component.newline()).append(t("&8Có thanh máu, chiêu"))
                .append(Component.newline()).append(t("&8có vòng đỏ báo trước:"))
                .append(Component.newline()).append(t("&8chạy ra mà né! Còn"))
                .append(Component.newline()).append(t("&850% máu: cuồng bạo."))
                .append(Component.newline()).append(t("&8Thưởng theo % sát"))
                .append(Component.newline()).append(t("&8thương gây ra."));
        pages.add(boss.build());

        // 12. Sự kiện
        pages.add(page(
                t("&4&lX. SỰ KIỆN"),
                t("&b◆ Linh Khí Triều"),
                t("&0  Linh khí x2."),
                t("&4◆ Yêu Thú Triều"),
                t("&0  Quái tràn ra từ vết"),
                t("&0  nứt. Diệt: x2 linh khí"),
                t("&5◆ Boss Xâm Lấn"),
                t("&0  Boss hiện gần bạn."),
                t("&6◆ Thiên Tài Địa Bảo"),
                t("&0  Theo cột kim quang"),
                t("&0  tìm rương báu, ai"),
                t("&0  mở trước được trước."),
                t("&8Tự diễn ra định kỳ.")));

        // 13. NPC
        pages.add(page(
                t("&4&lXI. NPC"),
                t("&0Chuột phải vào NPC:"),
                Component.empty(),
                t("&5Đan Các Chưởng Quỹ"),
                t("&0 Bán đan, phù, đan lô."),
                t("&6Tàng Kinh Các"),
                t("&0 Bán bí tịch, pháp bảo."),
                t("&2Nhiệm Vụ Đường"),
                t("&0 Mỗi ngày 1 nhiệm vụ:"),
                t("&0 diệt yêu, đào quặng,"),
                t("&0 đả tọa. Xong về nộp"),
                t("&0 nhận thưởng.")));

        // 14. Tông môn
        pages.add(page(
                t("&4&lXII. TÔNG MÔN"),
                Component.empty(),
                suggest("/tongmon tao ", "Lập tông (20 l.thạch)"),
                suggest("/tongmon moi ", "Mời đệ tử"),
                cmd("/tongmon vao", "Nhận lời mời"),
                cmd("/tongmon info", "Thông tin"),
                cmd("/tongmon roi", "Rời / giải tán"),
                Component.empty(),
                t("&0Đồng môn không thể"),
                t("&0đánh nhau.")));

        // 15. Lệnh nhanh
        pages.add(page(
                t("&4&lXIII. LỆNH NHANH"),
                cmd("/tt", "Xem nhanh"),
                cmd("/tt check", "Tu vi chi tiết"),
                cmd("/tt toa", "Đả tọa"),
                cmd("/tt dotpha", "Đột phá"),
                cmd("/tt phithang", "Phi thăng"),
                cmd("/tt top", "Xếp hạng"),
                cmd("/tongmon info", "Tông môn"),
                cmd("/tt sach", "Lấy lại sách"),
                Component.empty(),
                t("&8Chúc đạo hữu sớm"),
                t("&8ngày phi thăng!")));

        m.addPages(pages.toArray(new Component[0]));
        it.setItemMeta(m);
        return it;
    }
}
