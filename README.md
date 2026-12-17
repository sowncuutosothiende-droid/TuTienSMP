# TuTienSMP (Paper 1.21.4, Java 21)

## Build ra file .jar
Cách 1 (máy tính): cài JDK 21 và Maven, chạy `mvn package`, lấy file trong `target/`.

Cách 2 (GitHub): tạo repo, đưa toàn bộ nội dung thư mục này lên (gồm cả thư mục ẩn `.github`),
mở tab Actions, chờ build xong rồi tải artifact `TuTienSMP`.

## Cài
Chép file .jar vào `plugins/` rồi khởi động lại server.

## Lệnh
- `/tutien` (hoặc `/tt`): xem cảnh giới
- `/tutien sach`: lấy sách hướng dẫn Tu Tiên Nhập Môn (tự tặng khi vào lần đầu)
- `/tutien check [người]`: kiểm tra tu vi chi tiết (người khác chỉ xem được cảnh giới, op xem đầy đủ)
- `/tutien toa`: bật/tắt đả tọa
- `/tutien dotpha`: đột phá (thiên kiếp 3-9 đạo lôi theo cảnh giới)
- `/tutien phithang`: phi thăng khi đã đạt Chân Tiên và đủ linh khí (thành Tiên Nhân: bay, thêm máu)
- `/tutien chieu <khinhcong|hoacau|hoixuan|loiphap>`: dùng chiêu
- `/tutien mua <tukhi|hoihuyet|dokiep>`: mua đan dược (nhận vật phẩm vào túi)
- `/tutien top`: xếp hạng người đang online
- `/tutien boss`: triệu hồi Yêu Vương (op)
- `/tutien kho`: mở kho 45 vật phẩm tu tiên để lấy (op, shift-click lấy cả chồng)
- `/tutien set <người> <canhgioi|linhkhi> <giá trị>`: chỉnh để thử (op). Cảnh giới nhận tên hoặc số, ví dụ `9` = Độ Kiếp
- `/tutien give <người> <id> [số]`: đưa vật phẩm (op, chạy được từ console)
- `/tongmon tao <tên>` (20 linh thạch), `moi <người>`, `vao`, `roi`, `info`
- `/tutien reload`: tải lại config (op)

Cảnh giới (11 bậc): Phàm Nhân, Luyện Khí, Trúc Cơ, Kim Đan, Nguyên Anh, Hóa Thần, Luyện Hư, Hợp Thể, Đại Thừa, Độ Kiếp, Chân Tiên. Tên cảnh giới hiện trong bảng Tab (`show-realm-in-tab`).

Chỉnh cảnh giới và chỉ số trong `plugins/TuTienSMP/config.yml`.

Linh thạch: đào quặng (25%), giết quái (20%), trảm Yêu Vương (50).

## Vật phẩm tu tiên (bản 1.2.0)
Khai báo trong `plugins/TuTienSMP/items.yml` (45 món, 7 loại: Linh Thạch, Đan Dược, Phù Chú,
Bí Tịch & Ngọc Giản, Pháp Bảo, Lệnh Bài & Đỉnh, Linh Thảo & Yêu Đan).

- Tạm thời dùng hình vật phẩm vanilla. Mỗi món có `model` (custom model data) và id riêng để sau làm resource pack;
  bật `use-item-model: true` trong config.yml khi đã có pack (model `tutien:<id>`).
- **Kiểm tra cảnh giới**: mỗi món có `realm`. Chưa đủ cảnh giới thì không dùng được; pháp bảo chém chỉ gây 1 sát thương
  và hiệu ứng bị động không kích hoạt.
- Chuột phải để dùng. Đồ tu tiên không uống/đặt/ném/chế tạo như đồ vanilla.
- Luyện đan: chuột phải bằng Đan Lô/Đan Đỉnh để mở lò, công thức ở mục `alchemy`.
- Rơi đồ: cắt cỏ, hái nấm, thu hoạch cà rốt/khoai, đào quặng, giết quái, trảm Yêu Vương (mục `drops`).
- `skills-need-book: true` (config.yml) bắt buộc học chiêu từ bí tịch.

## Resource pack (hình vật phẩm)
Thư mục `resourcepack/` (bản nén sẵn: `TuTienPack.zip`), dành cho Minecraft 1.21.4.
1. Đưa `TuTienPack.zip` lên chỗ có link tải trực tiếp (GitHub Release, mc-packs.net...).
2. `server.properties`: `resource-pack=<link>` và `resource-pack-sha1=<mã sha1 của file zip>`.
3. `plugins/TuTienSMP/config.yml`: `use-item-model: true`, rồi `/tutien reload`.
   Đồ đã có trong túi từ trước vẫn giữ hình cũ, lấy đồ mới là thấy hình mới.

## Boss, sự kiện, NPC (bản 1.7.0)
- **Boss** (`bosses.yml`): 6 boss - Yêu Vương, Huyết Ma Lão Tổ, Băng Hồn Yêu Cơ, Hỏa Diễm Ma Quân, Thiên Ma, Cổ Ma Pháp Sư.
  Có thanh máu, 11 loại chiêu (sét, dậm đất, triệu hồi, hỏa vũ, băng phong, hút máu, thuấn di, mây độc, lao tới, gầm, thiên thạch),
  cuồng bạo ở 50% máu, chia thưởng theo % sát thương. Lệnh: `/tutien boss <id>`.
- **Sự kiện** (`config.yml` mục `events`): Linh Khí Triều Tịch, Yêu Thú Triều, Boss Xâm Lấn, Thiên Tài Địa Bảo.
  Tự mở mỗi 40 phút, hoặc `/tutien sukien <tên>`, dừng bằng `/tutien sukien dung`.
- **NPC** (`npcs.yml`): `/tutien npc tao <dan_cac|tang_kinh_cac|nhiem_vu>`, xóa: `/tutien npc xoa`.
  Đan Các và Tàng Kinh Các bán đồ bằng linh thạch, Nhiệm Vụ Đường giao nhiệm vụ hằng ngày.
