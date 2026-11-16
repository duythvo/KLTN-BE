# Tệp đính kèm trong biểu mẫu Word v3

Trong trình chỉnh sửa biến, chọn **Tệp đính kèm**. Mỗi biến cho phép chọn nhiều tệp, thêm tiếp và xoá riêng từng tệp. Word xuất ra hiển thị mỗi tên tệp trên một dòng dưới dạng hyperlink riêng. Cột trong bảng cũng hỗ trợ kiểu này. Dữ liệu một tệp đã lưu trước đây vẫn đọc được; khi nhập lại sẽ chuẩn hoá thành danh sách tệp.

Link trong Word mở `/form-attachments/:token` trên frontend. Người mở phải đăng nhập và có link hợp lệ. Link là quyền đọc tệp cho người dùng đã đăng nhập đang giữ link; đây không phải phân quyền riêng theo chủ sở hữu hồ sơ. Backend xác minh chữ ký trước khi lấy tệp từ `FileStorageService`. Không mở bucket công khai và không cần public cổng MinIO. PDF, PNG và JPEG xem được trên trang; các loại khác tải xuống để mở.

## Cấu hình khi deploy

```text
PUBLIC_APP_URL=https://sangkien.example.edu.vn
APP_ATTACHMENTS_SIGNING_KEY=<chuoi-bi-mat-ngau-nhien-co-dinh-it-nhat-32-ky-tu>
STORAGE_PROVIDER=minio
MINIO_ENDPOINT=http://minio:9000
```

- `PUBLIC_APP_URL` là URL frontend mà máy người dùng truy cập được. Không để mặc định `http://localhost:5173` trên server. Cho phép frontend gọi API qua reverse proxy hoặc cấu hình CORS cho đúng tên miền.
- Web server phải chuyển các URL frontend như `/form-attachments/...` về `index.html` để React Router mở được link trực tiếp từ Word.
- Giữ `APP_ATTACHMENTS_SIGNING_KEY` cố định giữa các lần khởi động và giữa các replica. Nếu bỏ trống, hệ thống dùng khóa ký JWT. Đổi khóa ký sẽ làm các link đính kèm cũ mất hiệu lực.
- MinIO và bucket phải giữ dữ liệu qua volume/ổ đĩa bền vững; backend cần truy cập được endpoint, bucket và thông tin đăng nhập đã cấu hình. Link chỉ hoạt động khi ứng dụng và tệp còn tồn tại.
- Link không chứa URL MinIO ký sẵn nên không hết hạn sau 7 ngày. Nếu đổi tên miền frontend, giữ redirect từ tên miền cũ để các file Word đã phát hành tiếp tục mở được.
- Giới hạn tải lên hiện tại: 10 MB theo cấu hình storage và multipart. Tệp được tải trước khi tạo Word, nên tệp đã tải lên nhưng người dùng huỷ form có thể còn trong storage.

Các giá trị file cũ chưa có `fileToken` cần tải lại tệp một lần để nhận link mới. Thay đổi này không cần migration cơ sở dữ liệu.
