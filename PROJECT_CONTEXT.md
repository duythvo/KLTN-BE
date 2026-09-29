# PROJECT CONTEXT — BỘ NHỚ DỰ ÁN QUẢN LÝ SÁNG KIẾN IUH

> **Tên dự án:** Web Quản lý Sáng kiến — Trường Đại học Công nghiệp TP.HCM (IUH)  
> **Phiên bản tài liệu:** 1.0  
> **Mục đích:** Lưu trữ bối cảnh, kiến trúc hệ thống, tiến độ và kế hoạch phát triển làm "Bộ nhớ dự án" cho các phiên làm việc tiếp theo.

---

## 1. TỔNG QUAN DỰ ÁN

### 1.1. Mục tiêu hệ thống
- **Chuyển đổi số toàn diện** quy trình đăng ký, thẩm định, xét duyệt và quản lý các **sáng kiến / cải tiến kỹ thuật / giải pháp công tác** tại Trường Đại học Công nghiệp TP.HCM (IUH).
- Thay thế quy trình nộp hồ sơ giấy thủ công bằng quy trình điện tử minh bạch, tối ưu hóa thời gian thẩm định, tự động hóa xuất tài liệu/biên bản và lưu trữ hồ sơ tập trung.
- Quản lý vòng đời sáng kiến qua 3 giai đoạn chính: **(1) Tạo hồ sơ sáng kiến** $\rightarrow$ **(2) Phê duyệt Cấp Khoa/Đơn vị** $\rightarrow$ **(3) Phê duyệt Cấp Trường & Công nhận**.

### 1.2. Đối tượng sử dụng (Target Users & Roles)
1. **Giảng viên / Cán bộ viên chức / Người lao động (`GIANG_VIEN`):**
   - Đăng ký, tạo và chỉnh sửa sáng kiến cá nhân / nhóm.
   - Nộp hồ sơ sáng kiến theo các đợt (`InnovationRound`).
   - Theo dõi tiến độ phê duyệt, xem chi tiết và thống kê sáng kiến cá nhân.
2. **Quản trị viên Khoa & Trưởng Khoa (`QUAN_TRI_VIEN_KHOA`, `TRUONG_KHOA`):**
   - Tiếp nhận hồ sơ sáng kiến thuộc Khoa/Đơn vị quản lý.
   - Thành lập và quản lý Hội đồng thẩm định cấp Khoa/Đơn vị.
   - Phê duyệt / từ chối hồ sơ sáng kiến cấp Khoa và chuyển cấp Trường.
3. **Thành viên Hội đồng & Thư ký (`TV_HOI_DONG`, `THU_KY`, `TV_HOI_DONG_TRUONG`):**
   - Thực hiện chấm điểm, nhận xét và thẩm định sáng kiến theo tiêu chí (`ScoringCriteria`).
   - Thư ký tổng hợp kết quả đánh giá và lập biên bản họp hội đồng.
4. **Admin Phòng QLKH & HTQT / Chủ tịch HĐ Trường (`QUAN_TRI_VIEN_QLKH_HTQT`, `CHU_TICH_HD_TRUONG`):**
   - Tạo và quản lý các đợt nộp sáng kiến (`InnovationRound`) và mẫu biểu form động (`FormTemplate`).
   - Thành lập Hội đồng thẩm định cấp Trường.
   - Ra quyết định công nhận sáng kiến cấp Trường (`FINAL_APPROVED`).
5. **Quản trị viên Hệ thống (`QUAN_TRI_VIEN_HE_THONG`):**
   - Quản lý người dùng (`User`), phòng ban (`Department`), danh mục vai trò (`Role`) và phân quyền hệ thống (`Permission`).

---

## 2. TECH STACK

### 2.1. Backend Framework & Libraries
- **Language & Runtime:** Java 21 (LTS).
- **Core Framework:** Spring Boot 4.1.0 (`spring-boot-starter-webmvc`, `spring-boot-starter-data-jpa`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `spring-boot-starter-cache`).
- **Object Storage & Document Processing:**
  - **MinIO SDK Java (v8.5.17):** Quản lý lưu trữ tài liệu đính kèm (`Attachment`) và biểu mẫu xuất ra trên bucket `kltn-docs`.
  - **Apache POI (v5.3.0):** Đọc, render và quét placeholder trên các template `.docx`.
  - **XDocReport Converter (v2.0.4):** Chuyển đổi các tài liệu biểu mẫu `.docx` sang `.pdf`.
- **Code Generation & Mapping:** MapStruct 1.6.3, Lombok 1.18.42, Lombok-Mapstruct binding.
- **API Documentation:** SpringDoc OpenAPI 3.0.0 (Swagger UI tại `/swagger-ui.html`).

### 2.2. Frontend Framework & Libraries
- **Core Framework:** React 19, Vite 8, TypeScript 6.
- **State Management & Data Fetching:** TanStack React Query v5 (Server state caching & async flow), Zustand (Global client state).
- **UI & Components:** TailwindCSS v4, Radix UI Primitives, Lucide React Icons, Sonner (Toast notifications), Class Variance Authority (CVA), Clsx, Tailwind Merge.
- **Forms & Validation:** React Hook Form.
- **Document & Visualization:** Mammoth / `docx-preview` (xem trước file tài liệu), Recharts (biểu đồ thống kê), `@dnd-kit` (kéo thả thành phần form template).

### 2.3. Database & Caching
- **Primary Database:** PostgreSQL (Hosted on AWS Neon Cloud Serverless Database).
- **Caching & In-memory Store:** Redis (Spring Data Redis, dùng cho caching, session management và quản lý JWT Blacklist/Logout).

### 2.4. Authentication & Authorization (Auth Architecture)
- **Authentication:** Stateless JWT (JSON Web Token) ký bằng HMAC-SHA256 (`jwt.signerKey`). Hỗ trợ cấu hình `valid-duration` (3600s) và `refreshable-duration` (36000s).
- **Security Chain:** Configured qua Custom `JwtDecoder`, `JwtAuthenticationEntryPoint`, `CorsConfigurationSource` (hỗ trợ origin frontend `http://localhost:5173`).
- **Authorization & RBAC:**
  - Role-Based Access Control tích hợp qua Spring Security `@EnableMethodSecurity`.
  - 9 Roles chính (`UserRole` enum): `GIANG_VIEN`, `QUAN_TRI_VIEN_KHOA`, `TRUONG_KHOA`, `TV_HOI_DONG`, `THU_KY`, `QUAN_TRI_VIEN_QLKH_HTQT`, `TV_HOI_DONG_TRUONG`, `CHU_TICH_HD_TRUONG`, `QUAN_TRI_VIEN_HE_THONG`.
  - Permission-based granular authorization qua bảng `Permission` liên kết với `Role`.

---

## 3. KIẾN TRÚC DATABASE & ENTITIES CHÍNH

### 3.1. Danh sách Entities nòng nốt
1. **`User`**: Người dùng hệ thống (Giảng viên, Cán bộ, Quản trị viên). Liên kết 1-nhiều với `Department`, `Role`, và `Permission`.
2. **`Department`**: Quản lý thông tin Khoa / Phòng ban / Đơn vị thuộc IUH.
3. **`Innovation` (Entity trung tâm)**:
   - Lưu giữ hồ sơ sáng kiến.
   - Gồm các field: `title`, `description`, `status` (`InnovationStatus`), `createdBy` (`User`), `department` (`Department`), `round` (`InnovationRound`).
   - Quan hệ 1-N với `FormData`, `Attachment`, `CoInnovation`.
4. **`InnovationRound`**: Vòng / đợt nộp sáng kiến do Phòng QLKH quản lý (`startDate`, `endDate`, `status`: OPEN/CLOSED).
5. **`FormTemplate` / `FormField` / `TemplateField` / `TemplateVersion`**:
   - Hệ thống biểu mẫu động cho từng đợt sáng kiến.
   - Định nghĩa các trường nhập liệu (`FieldTypeEnum`: TEXT, NUMBER, DATE, FILE, ...) và ràng buộc `required`, `displayOrder`.
6. **`FormData`**: Giá trị dữ liệu thực tế do Giảng viên nhập theo các `FormField` của một `Innovation`.
7. **`Attachment`**: Quản lý file tài liệu đính kèm (đường dẫn MinIO, tên file, dung lượng, `FileTypeEnum`).
8. **`CoInnovation`**: Thông tin đồng tác giả của sáng kiến.
9. **`Council` & `CouncilMember`**: Hội đồng thẩm định (cấp Khoa hoặc cấp Trường) và danh sách thành viên hội đồng kèm vai trò (Chủ tịch, Thư ký, Ủy viên).
10. **`Review`, `ReviewScore`, `ReviewComment`, `ScoringCriteria`, `SubCriteria`**: Quản lý dữ liệu thẩm định, phiếu chấm điểm và nhận xét của từng thành viên hội đồng.
11. **`InnovationDecision`**: Lưu trữ quyết định phê duyệt / từ chối của cấp Khoa hoặc cấp Trường.
12. **`GeneratedDocument` & `Report`**: Quản lý văn bản, biên bản họp và báo cáo xuất tự động.
13. **`DigitalSignature` & `UserSignatureProfile`**: Hạ tầng phục vụ tích hợp chữ ký số cho các cấp lãnh đạo/hội đồng.

### 3.2. Quy trình Trạng thái Sáng kiến (InnovationStatus Flow)

```mermaid
graph TD
    A[DRAFT - Lưu nháp] -->|Nộp hồ sơ| B[SUBMITTED - Đã nộp]
    B -->|Bắt đầu duyệt Khoa| C[PENDING_KHOA_REVIEW - Chờ Khoa duyệt]
    C -->|Hội đồng Khoa chấm| D[KHOA_REVIEWED - Khoa đã đánh giá]
    D -->|Khoa Thông qua| E[KHOA_APPROVED - Khoa duyệt]
    D -->|Khoa Từ chối| F[KHOA_REJECTED - Khoa từ chối]
    E -->|Gửi lên Trường| G[PENDING_TRUONG_REVIEW - Chờ Trường duyệt]
    G -->|Hội đồng Trường chấm| H[TRUONG_REVIEWED - Trường đã đánh giá]
    H -->|Trường Thông qua| I[TRUONG_APPROVED - Trường duyệt]
    H -->|Trường Từ chối| J[TRUONG_REJECTED - Trường từ chối]
    I -->|Chủ tịch HĐ Trường ký| K[FINAL_APPROVED - Phê duyệt cuối cùng]
```

---

## 4. DANH SÁCH MODULE ĐÃ HOÀN THÀNH (PROGRESS LOG)

- [x] **Module Authenticate & User Access Control:**
  - API Đăng nhập JWT, Introspect Token, Refresh Token, Change Password.
  - Quản lý người dùng, phân quyền chi tiết Role & Permission.
- [x] **Module Quản lý Phòng ban (Department):**
  - CRUD danh mục Khoa / Đơn vị.
- [x] **Module Quản lý Đợt Sáng kiến & Biểu mẫu Động (Round & Dynamic Form):**
  - Tạo và quản lý đợt nộp `InnovationRound`.
  - Quản lý thiết kế `FormTemplate`, `FormField`, phiên bản mẫu `TemplateVersion`.
- [x] **Module Sáng kiến dành cho Giảng viên (Scope Giai đoạn 1):**
  - `POST /api/innovations`: Tạo sáng kiến (chế độ `DRAFT` hoặc `SUBMIT`).
  - `POST /api/innovations/{id}/submit`: Nộp chính thức sáng kiến từ trạng thái nháp.
  - `GET /api/innovations`: Danh sách sáng kiến cá nhân (phân trang, lọc theo status/round, tìm kiếm).
  - `GET /api/innovations/{id}`: Xem chi tiết sáng kiến (bao gồm đầy đủ `FormData`, `Attachment`, `CoInnovation`).
  - `PUT /api/innovations/{id}`: Chỉnh sửa sáng kiến khi ở trạng thái `DRAFT` hoặc bị trả về.
  - `GET /api/innovations/statistics`: Thống kê số lượng sáng kiến cá nhân theo trạng thái/năm.
  - `GET /api/innovations/check-active-round`: Kiểm tra đợt nộp sáng kiến đang mở.
- [x] **Module Quản lý Storage & Document:**
  - Tích hợp MinIO Client upload/download tài liệu sáng kiến.
  - Mẫu xuất báo cáo Word sang PDF bằng Apache POI và XDocReport.
- [x] **Module Quản lý Hội đồng Base:**
  - Khai báo cấu trúc Hội đồng (`Council`) và Thành viên (`CouncilMember`).
- [x] **Frontend Web Application (IUH UI Portal):**
  - Trang đăng nhập, đổi mật khẩu, quản lý thông tin cá nhân.
  - Trang Dashboard thống kê (Recharts).
  - Trang Quản lý đợt nộp sáng kiến & Quản lý người dùng.
  - Trang thiết kế Form Template & Xuất văn bản tài liệu.
  - Trang Sáng kiến của tôi & Tạo/Chi tiết sáng kiến.

---

## 5. KẾ HOẠCH MODULE TIẾP THEO CẦN LÀM

1. **Module Phê duyệt & Chấm điểm Cấp Khoa (Giai đoạn 2):**
   - Xây dựng luồng phê duyệt cấp Khoa: Chuyển trạng thái `SUBMITTED` $\rightarrow$ `PENDING_KHOA_REVIEW` $\rightarrow$ `KHOA_APPROVED` / `KHOA_REJECTED`.
   - Giao diện và API cho Thư ký / Ủy viên Hội đồng Khoa nhập phiếu chấm điểm (`ReviewScore`) và nhận xét (`ReviewComment`).
   - Giao diện và API cho Trưởng Khoa ký duyệt / ban hành kết quả đánh giá cấp Khoa.
2. **Module Phê duyệt & Chấm điểm Cấp Trường (Giai đoạn 3):**
   - Xây dựng luồng phê duyệt cấp Trường (`PENDING_TRUONG_REVIEW` $\rightarrow$ `TRUONG_APPROVED` $\rightarrow$ `FINAL_APPROVED`).
   - Admin Phòng QLKH & HTQT lập Hội đồng thẩm định cấp Trường.
   - Thẩm định, chấm điểm cấp Trường và kết xuất biên bản tổng hợp.
   - Chủ tịch Hội đồng Trường phê duyệt ra quyết định công nhận cấp Trường.
3. **Tích hợp Chữ ký số (Digital Signature Integration):**
   - Tích hợp chứng thư số / Chữ ký số PKI cho Trưởng Khoa và Chủ tịch HĐ Trường ký trực tiếp trên file PDF văn bản được xuất ra (`DigitalSignature`).
4. **Hệ thống Thông báo (Notifications & Real-time):**
   - Tích hợp gửi Mail / WebSocket thông báo tự động cho Giảng viên khi sáng kiến chuyển trạng thái hoặc bị trả về.
5. **Báo cáo & Export Nâng cao:**
   - Xuất dữ liệu thống kê sáng kiến công nhận theo năm / theo Khoa ra file Excel/PDF cho Phòng QLKH & HTQT.
