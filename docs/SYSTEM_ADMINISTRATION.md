# Quản trị hệ thống

Nhánh `feat/system-administration` được tạo từ `fix/innovation-round-phases` (BE: `d212212`, FE: `a39cb6a`). Hai repository được triển khai trong worktree riêng để giữ nguyên thay đổi chưa commit ở workspace chính.

## Khảo sát và quyết định phạm vi

| Hệ thống / nguồn chính thức | Chức năng tham khảo | Áp dụng vào KLTN |
| --- | --- | --- |
| [OJS 3.4 – Users and Roles](https://github.com/pkp/pkp-docs/blob/main/learning-ojs/3.4/en/users-and-roles.md) | Thêm/sửa/tìm tài khoản, gán vai trò, vô hiệu hóa/kích hoạt lại, hỗ trợ đổi mật khẩu. OJS giữ tài khoản và liên kết nghiệp vụ khi vô hiệu hóa. | Cấp tài khoản kèm vai trò/đơn vị, sửa thông tin/quyền, khóa/mở khóa, cấp lại mật khẩu. Giữ hồ sơ sáng kiến và chữ ký. |
| [DSpace – EPerson groups API](https://github.com/DSpace/RestContract/blob/main/epersongroups.md) | Quản lý thành viên nhóm; nhóm Administrator có tính chất hệ thống. | Sử dụng vai trò hiện có; chặn người dùng thường gọi API quản trị và tự nâng quyền. |
| [PostgreSQL – pg_dump](https://www.postgresql.org/docs/current/app-pgdump.html), [pg_restore](https://www.postgresql.org/docs/current/app-pgrestore.html) | Dump nhất quán một CSDL, định dạng custom có thể khôi phục bằng pg_restore. | Tạo ZIP chứa `database.dump`, các tệp gốc hoặc cả hai; kiểm tra header PGDMP, kích thước và SHA-256. |

Nhật ký quản trị và thu hồi phiên khi thay đổi quyền là quyết định triển khai của KLTN. Không sao chép các chức năng đăng nhập thay người dùng, gộp tài khoản hoặc gửi email hàng loạt của OJS.

## Các bước triển khai

1. Sửa quyền truy cập API trước khi ghi dữ liệu; thêm trạng thái khóa và phiên bản token.
2. Hoàn thiện cấp tài khoản, khóa/mở, cấp lại mật khẩu; không để bộ khởi tạo ghi đè lựa chọn của admin khi khởi động lại.
3. Thay dữ liệu sao lưu giả bằng tác vụ backend, file ZIP thật và nhật ký lưu trong CSDL.
4. Kiểm thử API qua HTTP thật, khôi phục CSDL riêng, kiểm tra kho tệp local/MinIO và thao tác trình duyệt.

## API và hành vi

- `POST /users`: chỉ `ADMIN` hoặc `QUAN_TRI_VIEN_HE_THONG`; các trường `roles`, `departmentId` là tùy chọn, vai trò mặc định `USER` cho client cũ.
- `PUT /users/{id}`: người dùng sửa thông tin của mình; chỉ admin được gán vai trò. Không được tự thay đổi vai trò của mình.
- `PUT /admin/users/{id}/status`: `{ "active": false }` để khóa, `true` để mở. Không được tự khóa.
- `PUT /admin/users/{id}/password`: `{ "password": "..." }`, yêu cầu ít nhất 8 ký tự, có hoa/thường/số/ký tự đặc biệt.
- `DELETE /users/{id}` giữ tương thích URL nhưng chuyển thành khóa tài khoản, tránh cascade xóa hồ sơ nghiệp vụ.
- Khóa/mở, cấp lại mật khẩu và thay đổi vai trò tăng `tokenVersion`; token cũ không được dùng để gọi API hoặc refresh. Token cũ chưa có claim vẫn hợp lệ khi tài khoản có phiên bản 0.
- `GET/POST /admin/backups`: danh sách phân trang / tạo tác vụ (`DATABASE`, `STORAGE`, `FULL`); POST trả 202.
- `GET /admin/backups/{id}/download`, `DELETE /admin/backups/{id}`: tải bản hoàn tất / xóa bản không đang chạy.
- `GET /admin/audit`: nhật ký phân trang gồm tác nhân, thời gian, thao tác và ID đối tượng; không lưu mật khẩu.

## Cấu hình và vận hành

Ứng dụng phải có cấu hình kết nối PostgreSQL, Redis, JWT và storage hiện có. File `application.yaml` ở nhánh gốc đang rỗng; cung cấp các cấu hình đó qua môi trường hoặc profile triển khai riêng.

Nếu không dùng `spring.jpa.hibernate.ddl-auto=update`, áp dụng `scripts/admin-schema.sql` trước khi chạy phiên bản mới. Script thêm cột với giá trị mặc định để tài khoản cũ tiếp tục đăng nhập. Index duy nhất yêu cầu đối chiếu và xử lý mã cá nhân trùng lặp có sẵn trước khi triển khai; script dừng nếu phát hiện trùng.

```yaml
admin:
  backup:
    directory: /var/lib/kltn/backups
    pg-dump: pg_dump
    timeout-seconds: 600
```

Cài PostgreSQL client cùng major hoặc mới hơn server; tài khoản CSDL phải đọc được dữ liệu cần sao lưu. `pg_dump` chạy bằng danh sách tham số, không qua shell. Thông tin kết nối lấy từ `spring.datasource`, mật khẩu truyền qua môi trường tiến trình. `sslmode` trong JDBC URL được giữ lại.

Nếu chạy client thông qua container, có thể cấu hình `command-prefix` (danh sách tham số) trước `pg-dump`; profile kiểm thử minh họa `docker exec`. File dump đi qua stdout, không cần mount đường dẫn Windows vào container.

Thư mục backup cần nằm ngoài kho tệp và ngoài thư mục public; cấp quyền truy cập cho tài khoản hệ điều hành chạy backend. File backup chứa dữ liệu nhạy cảm; dùng ổ đĩa mã hóa và sao chép ra nơi lưu độc lập theo quy trình vận hành.

`app.cors.allowed-origins` nhận danh sách origin, mặc định `http://localhost:5173`.

Mỗi tiến trình backend chạy tối đa một tác vụ backup. Khi khởi động lại, tác vụ dở dang được đánh dấu thất bại. Bản lỗi không được tải xuống. Chưa hỗ trợ điều phối nhiều instance, lập lịch tự động, retention tự xóa hoặc mã hóa ZIP tại ứng dụng.

## Khôi phục

1. Tải ZIP, so SHA-256 với giá trị trên giao diện; giải nén vào thư mục riêng.
2. Tạo CSDL đích mới. Chạy `pg_restore --no-owner --no-acl --exit-on-error --dbname=<new_database> database.dump`.
3. Với MinIO, khôi phục nội dung `storage/` thành object key tương ứng; với local, đưa về thư mục `storage.base-path`.
4. Kiểm tra số bản ghi, liên kết hồ sơ, tệp và đăng nhập trước khi chuyển cấu hình ứng dụng sang dữ liệu khôi phục.

`FULL` lấy CSDL rồi kho tệp, không phải snapshot nguyên tử giữa hai dịch vụ. Tạm dừng thao tác ghi để có bản chụp phối hợp. Không có nút khôi phục ghi đè CSDL đang chạy. Backup CSDL không chứa cấu hình triển khai, JWT secret, Redis hoặc các role/tablespace PostgreSQL toàn cluster; các phần này cần quy trình sao lưu riêng.

## Kiểm thử lặp lại

Dùng PostgreSQL riêng, không dùng CSDL nghiệp vụ:

```powershell
docker run -d --name kltn-admin-test-db -e POSTGRES_PASSWORD=admin-test-only -e POSTGRES_DB=kltn_admin_test -p 55438:5432 postgres:17-alpine
./mvnw.cmd '-Dtest=SystemAdministrationIT,SystemBackupServiceTest,InitialAccountPreservationTest' '-Dkltn.admin.tests=true' test
```

Profile `src/test/resources/application-admin-it.yaml` dùng Redis DB 14, storage/backup dưới `target/` và PostgreSQL cổng 55438. Bài test tạo CSDL `kltn_admin_restored` trong container để khôi phục và đối chiếu tài khoản đã cấp. Test MinIO riêng (`MinioBackupIT`) được bật khi có `ADMIN_IT_MINIO_ACCESS`, `ADMIN_IT_MINIO_SECRET`, tùy chọn `ADMIN_IT_MINIO_ENDPOINT`; chỉ tạo/xóa các bucket ngẫu nhiên của bài test.

Frontend: `npm ci`, `npx playwright install chromium`, chạy backend test với `--spring.config.additional-location=file:./src/test/resources/application-admin-it.yaml --server.port=18086`, frontend với `VITE_API_BASE_URL=http://localhost:18086` trên cổng 15173. Đặt `ADMIN_LOGIN`, `ADMIN_PASSWORD` cho tài khoản admin trong CSDL thử nghiệm và chạy `npm run test:admin`. Kết quả, screenshot và file tải xuống nằm trong `artifacts/admin/` (không commit).

Giao diện theo màu IUH #21409A, bảng và biểu mẫu hiện có; không thêm hiệu ứng trang trí. Các nút mới có nhãn truy cập, trạng thái chờ và xác nhận trước khi khóa/xóa. Nghiên cứu UI tập trung vào báo lỗi có thể đọc bằng công cụ hỗ trợ và giữ thao tác bàn phím.

## Kết quả xác minh ngày 2026-11-04

- 12 bài kiểm thử quản trị mới đạt: 4 bài HTTP tích hợp (bao gồm khôi phục PostgreSQL), 6 bài backup, 1 bài giữ cấu hình tài khoản qua khởi động lại và 1 bài MinIO thật (backup/restore sang bucket riêng).
- 10 luồng trình duyệt đạt: tạo/sửa tài khoản, tìm kiếm/lọc đơn vị, khóa/mở, cấp lại mật khẩu và xác nhận không khớp, ba loại backup/tải/xóa/reload, nhật ký, giao diện 390px, lỗi kết nối/thử lại và chặn người dùng thường. Không có lỗi JavaScript `pageerror`.
- Frontend production build và ESLint các tệp chức năng mới/chỉnh sửa đạt. Vite vẫn báo cảnh báo CSS selector và kích thước chunk từ phần mã hiện có.
- Migration SQL đã chạy hai lần thành công trên CSDL thử nghiệm.
- Tổng hợp bộ hồi quy backend: 171/172 bài đạt. Bài `DocxSyncAndGenerateTest.testFixWhitespaceAndTableCellsAndColonSpace` lỗi khoảng trắng trước/sau `Giới tính:`. Đã chạy độc lập trên checkout nguyên gốc `fix/innovation-round-phases` (`d212212`) và tái hiện cùng lỗi. `DocxGenerator.java` và bài test này giữ nguyên hash so với nhánh gốc; không sửa bộ máy DOCX trong nhiệm vụ quản trị.

Trong lượt chạy toàn bộ đầu tiên, test HTTP trùng cổng với máy chủ kiểm thử trình duyệt. Test đã chuyển sang cổng ngẫu nhiên và được chạy lại thành công; không cần dừng dịch vụ khác để chạy test HTTP.
