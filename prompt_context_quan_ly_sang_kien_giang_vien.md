1# PROMPT CONTEXT — HỆ THỐNG QUẢN LÝ SÁNG KIẾN
## Phạm vi: Role "Giảng viên/Cán bộ viên chức" — CHƯA tích hợp chữ ký số

---

## 1. BỐI CẢNH TỔNG QUAN HỆ THỐNG

Đây là hệ thống quản lý và xét duyệt **sáng kiến** (initiative/đề tài cải tiến) trong một trường đại học, trải qua nhiều cấp phê duyệt:

1. **Giai đoạn tạo hồ sơ** — Giảng viên/Cán bộ viên chức tạo và nộp hồ sơ sáng kiến.
2. **Giai đoạn duyệt cấp Khoa/Đơn vị** — Trưởng đơn vị ký duyệt hồ sơ → thành lập Hội đồng cấp Đơn vị → Hội đồng xét duyệt (công nhận true/false) → nếu công nhận, thư ký tổng hợp danh sách → Trưởng đơn vị ký tên → gửi lên Phòng QLKH & HTQT.
3. **Giai đoạn duyệt cấp Trường** — Admin Phòng QLKH & HTQT thành lập Hội đồng cấp Trường → Hội đồng xét duyệt (công nhận true/false) → nếu công nhận, thư ký tổng hợp danh sách → Chủ tịch Hội đồng Trường ký tên → kết thúc quy trình.

> **Lưu ý phạm vi:** Prompt này CHỈ tập trung code phần **Giai đoạn 1 — vai trò Giảng viên**, tức là tạo/quản lý sáng kiến từ phía người tạo. Các giai đoạn duyệt Khoa/Trường và chữ ký số sẽ làm ở các đợt sau, KHÔNG code trong lần này. Tuy nhiên cần thiết kế entity/API sao cho không xung đột với các giai đoạn sau (ví dụ: trạng thái `Innovation` phải có chỗ cho các bước duyệt tiếp theo).

---

## 2. ACTIVITY DIAGRAM CHI TIẾT — "TẠO SÁNG KIẾN" (vai trò Giảng viên)

Luồng nghiệp vụ 2 lane: **Giảng viên** và **Hệ thống**.

1. Giảng viên **nhập thông tin sáng kiến / upload file** (dữ liệu form động theo `FormTemplate`/`FormField`, kèm `Attachment`).
2. Giảng viên chọn **Lưu nháp** hoặc **Nộp**.

### Nhánh "Lưu nháp"
3. Hệ thống **kiểm tra giai đoạn** (có đang trong giai đoạn cho phép tạo/lưu nháp sáng kiến hay không — dựa trên `InnovationRound` đang mở).
4. Hợp lệ?
   - **Có** → lưu ở trạng thái `DRAFT` → Giảng viên nhận thông báo thành công.
   - **Không** → hệ thống trả lỗi → Giảng viên nhận thông báo lỗi.

### Nhánh "Nộp sáng kiến"
3. Hệ thống **kiểm tra các điều kiện**:
   - CA Status (trạng thái tài khoản — bỏ qua nếu chưa có, để placeholder)
   - Giai đoạn (còn trong thời gian `InnovationRound` cho phép nộp không)
   - Deadline (có trễ hạn so với `InnovationRound.endDate` không)
   - Chữ ký số (**bỏ qua trong lần code này** — để TODO, luôn coi như hợp lệ)
   - Các điều kiện khác: dữ liệu form bắt buộc (`FormField.required`) đã được điền đủ chưa
4. Hợp lệ?
   - **Có** → lưu dữ liệu sáng kiến với trạng thái `SUBMITTED` → gửi thông báo thành công → Giảng viên nhận thông báo thành công.
   - **Không** → hệ thống trả lỗi → Giảng viên nhận thông báo lỗi (kèm lý do cụ thể, ví dụ: "Đã quá hạn nộp", "Thiếu trường bắt buộc: ...", "Không nằm trong giai đoạn cho phép").

**Yêu cầu kỹ thuật cho AI khi code phần này:**
- Validate theo từng điều kiện riêng biệt, trả về mã lỗi + message rõ ràng cho từng loại lỗi (không gộp chung một exception "invalid").
- Việc "Lưu nháp" và "Nộp" dùng chung 1 entity `Innovation`, chỉ khác `status` và tập validation áp dụng (Lưu nháp validate nhẹ hơn Nộp).

---

## 3. USE CASE DIAGRAM — Actor: "Cán bộ/viên chức/người lao động"

Actor include vào use case gốc **"Quản lý sáng kiến"**, với các use case mở rộng (`<<extend>>`):

| Use case | Mô tả |
|---|---|
| Tạo sáng kiến | Giảng viên tạo hồ sơ sáng kiến mới (lưu nháp hoặc nộp ngay) |
| Nộp sáng kiến | Nộp một sáng kiến đang ở trạng thái nháp (DRAFT → SUBMITTED) |
| Xem danh sách sáng kiến | Xem danh sách sáng kiến do chính mình tạo (có filter/tìm kiếm/phân trang) |
| Xem chi tiết sáng kiến | Xem đầy đủ thông tin 1 sáng kiến, bao gồm form data, attachment, đồng tác giả |
| Chỉnh sửa sáng kiến | Sửa thông tin sáng kiến — CHỈ khi đang ở trạng thái cho phép sửa (DRAFT hoặc bị trả về) |
| Xem thống kê sáng kiến | Xem thống kê tổng quan (số lượng theo trạng thái, theo năm, v.v.) của sáng kiến do mình tạo |

---

## 4. ENTITY LIÊN QUAN (chỉ phần cần cho scope này)

> Toàn bộ entity dưới đây đã có sẵn trong dự án. AI KHÔNG cần tạo lại từ đầu nếu đã tồn tại — chỉ bổ sung field/quan hệ còn thiếu và tập trung viết Service/Controller/DTO cho các use case ở mục 3.

### User
Người dùng hệ thống (giảng viên, cán bộ...). Có thông tin cá nhân, email, số điện thoại, mật khẩu, phòng ban (`Department`), vai trò (`Role`), và quan hệ với `Innovation`, hội đồng, form, chữ ký số.

### Department
Phòng ban/khoa/đơn vị. Mỗi `User` thuộc 1 `Department`; mỗi `Innovation` có thể gắn với 1 `Department`.

### Innovation (entity trung tâm)
- Tên sáng kiến
- `status` (enum `InnovationStatus`: DRAFT, SUBMITTED, PENDING_REVIEW, APPROVED, REJECTED, ... — xem mục 5)
- Người tạo (`createdBy` → `User`)
- Phòng ban liên quan (`Department`)
- Dữ liệu form (`FormData` — quan hệ 1-nhiều)
- Tài liệu đính kèm (`Attachment` — quan hệ 1-nhiều)
- Đồng tác giả (`CoInnovation` — quan hệ 1-nhiều)
- Vòng đánh giá liên quan (`InnovationRound`)
- Các trường audit: `createdAt`, `updatedAt`

### InnovationRound
Vòng đánh giá/nộp sáng kiến. Có `startDate`, `endDate`, `status`, liên kết `Council` và `FormTemplate` áp dụng cho vòng đó. **Giảng viên chỉ được tạo/nộp sáng kiến khi có `InnovationRound` đang mở (status = OPEN) và trong khoảng `startDate`–`endDate`.**

### FormTemplate
Mẫu biểu mẫu nhập liệu cho sáng kiến (theo từng `InnovationRound`). Có cấu trúc lưu dạng JSON hoặc quan hệ với `FormField`.

### FormField
Trường dữ liệu của form: tên, mô tả, `FieldTypeEnum` (kiểu dữ liệu), `required` (bắt buộc hay không), thứ tự hiển thị (`displayOrder`).

### FormData
Giá trị thực tế Giảng viên nhập cho từng `FormField` của 1 `Innovation`.

### Attachment
Tài liệu đính kèm: tên file, `FileTypeEnum`, đường dẫn lưu trữ, kích thước, thông tin tạo/sửa. Gắn với `Innovation`.

### CoInnovation
Đồng tác giả của sáng kiến — một `Innovation` có thể có nhiều đồng tác giả (`User`).

### Enum cần dùng trong scope này
- **InnovationStatus**: `DRAFT`, `SUBMITTED`, `PENDING_REVIEW`, `APPROVED`, `REJECTED` (tên cụ thể tuỳ theo enum hiện có trong code — AI cần đọc file enum thực tế trước khi code, KHÔNG tự đặt tên khác nếu enum đã tồn tại).
- **FieldTypeEnum**: kiểu trường trong form (TEXT, NUMBER, DATE, FILE, ...).
- **FileTypeEnum**: loại file đính kèm (PDF, DOCX, IMAGE, ...).

> Các entity/enum liên quan đến Hội đồng, Review, chữ ký số (`Council`, `CouncilMember`, `Review`, `InnovationDecision`, `Regulation`, `DigitalSignature`, `UserSignatureProfile`, `SignatureStatusEnum`, `ReviewCouncilLevelEnum`, `UserRole`) **KHÔNG thuộc phạm vi lần code này**, chỉ cần biết chúng tồn tại để không phá vỡ quan hệ dữ liệu.

---

## 5. YÊU CẦU NGHIỆP VỤ CHI TIẾT CHO TỪNG USE CASE

### 5.1 Tạo sáng kiến (`POST /api/innovations`)
- Input: thông tin cơ bản (tên sáng kiến, mô tả...), danh sách `FormData` theo `FormTemplate` của `InnovationRound` đang mở, danh sách file đính kèm, danh sách đồng tác giả (nếu có).
- Param `action`: `DRAFT` hoặc `SUBMIT`.
- Validate theo action (xem mục 2).
- Trả về `Innovation` vừa tạo kèm `status`.

### 5.2 Nộp sáng kiến (`POST /api/innovations/{id}/submit`)
- Dùng cho trường hợp sáng kiến đã ở trạng thái `DRAFT`, giờ nộp chính thức.
- Validate đầy đủ các điều kiện ở mục 2 (nhánh Nộp).
- Chuyển `status`: `DRAFT` → `SUBMITTED`.
- Chỉ chủ sở hữu (`createdBy`) mới được nộp.

### 5.3 Xem danh sách sáng kiến (`GET /api/innovations`)
- Chỉ trả về sáng kiến do chính user đang đăng nhập tạo (`createdBy = currentUser`), trừ khi sau này bổ sung quyền xem của Trưởng đơn vị/Hội đồng (không thuộc scope này).
- Hỗ trợ phân trang (`page`, `size`), filter theo `status`, theo `InnovationRound`, tìm kiếm theo tên.
- Trả về dạng tóm tắt (không cần full `FormData`/`Attachment` trong list).

### 5.4 Xem chi tiết sáng kiến (`GET /api/innovations/{id}`)
- Trả về đầy đủ: thông tin cơ bản, toàn bộ `FormData`, `Attachment`, `CoInnovation`.
- Chỉ chủ sở hữu hoặc đồng tác giả được xem (kiểm tra quyền).

### 5.5 Chỉnh sửa sáng kiến (`PUT /api/innovations/{id}`)
- Chỉ cho phép sửa khi `status` là `DRAFT` hoặc trạng thái bị trả về để chỉnh sửa (ví dụ `REJECTED` nếu nghiệp vụ cho phép sửa lại — cần xác nhận thêm, xem mục 7).
- Không cho sửa khi đã ở trạng thái đang được hội đồng xét duyệt (`SUBMITTED`/`PENDING_REVIEW` trở lên).
- Áp dụng lại toàn bộ validate như khi tạo mới.

### 5.6 Xem thống kê sáng kiến (`GET /api/innovations/statistics`)
- Thống kê số lượng sáng kiến của chính user theo `status`.
- Thống kê theo năm/theo `InnovationRound`.
- Trả về dạng tổng hợp (count theo từng nhóm), không cần biểu đồ phía backend — chỉ trả dữ liệu số.

---

## 6. YÊU CẦU KIẾN TRÚC & CODING CONVENTION

Theo đúng phong cách đã dùng ở các dự án trước (VietVivu, MyChatApp, ToDoList):

- **Kiến trúc layered**: Controller → Service (interface + impl) → Repository (Spring Data JPA) → Entity.
- **DTO riêng biệt** cho Request/Response, không expose Entity trực tiếp ra ngoài.
- **Bean Validation** (`@NotNull`, `@NotBlank`, `@Size`, ...) ở tầng DTO cho các trường cơ bản; validate nghiệp vụ phức tạp (giai đoạn, deadline, điều kiện nộp) xử lý riêng ở Service.
- **GlobalExceptionHandler** dùng `@RestControllerAdvice`, custom exception theo từng loại lỗi nghiệp vụ (ví dụ: `InnovationRoundClosedException`, `DeadlineExceededException`, `MissingRequiredFieldException`, `InvalidStatusTransitionException`), mỗi loại có mã lỗi riêng (tương tự code 1003 đã dùng cho validation error ở project ToDoList).
- **PostgreSQL** làm database chính.
- **Spring Boot only**, chưa cần frontend trong đợt này.
- Không code phần chữ ký số — nếu có điều kiện liên quan đến chữ ký số trong validate, để dưới dạng `// TODO: tích hợp chữ ký số sau` và mặc định coi là hợp lệ (`true`).
- Đặt tên package/class theo cấu trúc hiện có của dự án (AI cần đọc code hiện tại trước khi thêm mới, không tạo trùng entity/enum đã có).

---

## 7. CÂU HỎI CẦN LÀM RÕ TRƯỚC KHI CODE (AI nên hỏi lại nếu chưa rõ)

1. Sáng kiến ở trạng thái `REJECTED` (bị hội đồng từ chối) có được phép **chỉnh sửa và nộp lại** không, hay phải tạo mới hoàn toàn?
2. Một Giảng viên có được tạo nhiều sáng kiến trong cùng 1 `InnovationRound` không, hay giới hạn 1 sáng kiến/vòng?
3. Đồng tác giả (`CoInnovation`) có cần xác nhận (accept/reject lời mời) hay được thêm trực tiếp bởi người tạo?
4. Giới hạn định dạng/kích thước file cho `Attachment` là bao nhiêu?
5. `FormTemplate` áp dụng cố định theo `InnovationRound`, hay Giảng viên được chọn loại biểu mẫu khi tạo sáng kiến?

---

## 8. TÓM TẮT YÊU CẦU CHO AI THỰC HIỆN

Hãy code phần backend Spring Boot cho **role Giảng viên** trong hệ thống Quản lý sáng kiến, với đầy đủ 6 use case: Tạo, Nộp, Xem danh sách, Xem chi tiết, Chỉnh sửa, Xem thống kê sáng kiến — tuân theo đúng luồng nghiệp vụ ở mục 2, entity ở mục 4, chi tiết API ở mục 5, và convention kiến trúc ở mục 6. Chưa code chữ ký số và chưa code các giai đoạn duyệt cấp Khoa/Trường. Nếu thiếu thông tin, hãy hỏi lại theo các câu hỏi gợi ý ở mục 7 trước khi giả định.
