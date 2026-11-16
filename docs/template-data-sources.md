# Nguồn dữ liệu biểu mẫu

Sau khi tải mẫu Word lên và quét biến, chọn **Nguồn dữ liệu** tại biến hoặc cột bảng.

| Nguồn | Cấu hình |
|---|---|
| Dữ liệu sáng kiến | Tên, tất cả tác giả, tác giả chính, loại chấm điểm, căn cứ, kết luận, trạng thái, đơn vị, năm học, STT |
| Dữ liệu người dùng | Hồ sơ tác giả của sáng kiến ở dòng hiện tại; dùng người đăng nhập khi không chọn sáng kiến |
| Tham chiếu từ mẫu khác | Chọn mẫu và biến/cột, tùy chọn ghép bằng `{bien}` hoặc `{bang.cot}` |
| Điểm HĐ Khoa | Tổng điểm, một tiêu chí cha, hoặc danh sách tiêu chí cha và điểm |
| Danh sách sáng kiến | Áp dụng cho bảng/nhóm lặp, lọc loại chấm điểm và trạng thái |

Bảng tổng hợp: đặt nguồn bảng là **Danh sách sáng kiến**, sau đó đặt nguồn từng cột. Mỗi sáng kiến có một dòng logic; tất cả tác giả nằm chung một ô. Cột nhập tay (như ghi chú) vẫn sửa được, được giữ theo mã sáng kiến khi làm mới hoặc đổi thứ tự. Dữ liệu tính tự động bị khóa.

Điểm chỉ lấy từ hội đồng khoa đã hoàn thành của đúng đợt và sáng kiến được phân công. Loại phiếu của tác giả/đồng tác giả, tính trung bình các phiếu hợp lệ; điểm tiêu chí cha là tổng các tiêu chí con trong từng phiếu rồi lấy trung bình. Điểm thiếu để trống, không thay bằng 0. Điểm hiển thị một chữ số thập phân.

Tham chiếu lấy bản điền gần nhất của đúng mẫu và cùng sáng kiến. Chưa có bản điền sẽ báo thiếu dữ liệu. Không cho tham chiếu vòng hoặc tham chiếu bảng tổng hợp khác. Thuộc tính ngoài hồ sơ hiện có, ví dụ chức vụ, có thể lấy từ biến mẫu nguồn hoặc nhập tay.

Mở, xem trước và tải Word/PDF đều lấy lại nguồn hiện tại; phiên bản mẫu của tài liệu vẫn được giữ. Nguồn bắt buộc còn thiếu chặn xuất tài liệu. Trưởng khoa chỉ lấy sáng kiến thuộc khoa; quản trị viên có thể chọn đơn vị. Mặc định không đưa bản nháp vào bảng.

Bảng Word có nhiều hàng cho một sáng kiến: bấm **Quét bảng**, kiểm tra **Hàng bắt đầu lặp** và **Số hàng trong một cụm mẫu**. Hệ thống gợi ý cụm qua ô gộp dọc và hiển thị lưới các ô. Chọn **Giữ nguyên** cho nhãn hạng mục/căn cứ cố định, **Tạo biến** cho ô cần điền; sửa nhãn và mã biến ngay trong ô. Mặc định ô có chữ được giữ nguyên, ô trống có tiêu đề/nhãn hàng được đề xuất tạo biến. Các hàng điểm có biến riêng để cấu hình nguồn tiêu chí cha/tổng điểm. Mỗi sáng kiến lặp nguyên cụm, giữ ô gộp và chữ cố định.

Phạm vi cắt ngang ô gộp, mã biến trùng, không chọn biến hoặc có bảng lồng trong cụm sẽ bị chặn. Các hàng ngoài cụm không bị xóa. Khi quét lại, mã và nguồn của biến được giữ nếu không đổi mã; nội dung đã bị thay bằng biến không tự khôi phục, cần dùng Word gốc nếu muốn lấy lại chữ. Bảng lồng chưa được hỗ trợ tự quét.

Migration `V2_10__document_source_context.sql` thêm ngữ cảnh đợt/đơn vị và liên kết dòng vào tài liệu đã sinh. Cấu hình Hibernate dùng Jackson 3 để đọc được nội dung JSON phiếu chấm. Cần khởi động lại backend và áp dụng migration theo quy trình hiện có.
