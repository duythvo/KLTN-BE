# TỔNG QUAN TOÀN BỘ HỆ THỐNG QUẢN LÝ SÁNG KIẾN & ĐÁNH GIÁ THI ĐUA - KHEN THƯỞNG (IUH-EES)
**Trường Đại học Công nghiệp TP. Hồ Chí Minh (IUH)**

---

## 1. Giới thiệu Tổng quan & Kiến trúc Hệ thống

Hệ thống **IUH-EES (Innovation & Emulation-Evaluation System)** là nền tảng chuyển đổi số toàn diện các hoạt động khoa học - công nghệ và đánh giá xếp loại thi đua khen thưởng của Trường Đại học Công nghiệp TP.HCM. Hệ thống tích hợp hai phân hệ nghiệp vụ độc lập nhưng liên kết chặt chẽ về dữ liệu:

```mermaid
graph TD
    User([Toàn thể Viên chức / Giảng viên IUH]) --> Switcher{Bộ chuyển mạch Phân hệ\nSidebar Module Switcher}
    
    Switcher -->|Phân hệ Sáng kiến| MOD_SK[1. Phân hệ Quản lý Sáng kiến Cải tiến]
    Switcher -->|Phân hệ Đánh giá & TĐKT| MOD_DG[2. Phân hệ Đánh giá & Thi đua Khen thưởng]
    
    MOD_SK --> DB[(Cơ sở dữ liệu Hợp nhất\nMySQL / MariaDB)]
    MOD_DG --> DB
    
    DB --> Output1[Công nhận Sáng kiến Cấp Cơ sở / Toàn trường]
    DB --> Output2[Gói 5 Hồ sơ Thi đua Cấp Khoa gửi Cấp Trường]
    DB --> Output3[Quyết định Khen thưởng & Bỏ phiếu Bầu chọn]
```

### 1.1. Công nghệ Cốt lõi (Tech Stack)
- **Frontend**:
  - React 18, Vite, TypeScript.
  - Giao diện: TailwindCSS, Shadcn/UI, Lucide Icons.
  - Xử lý Biểu mẫu & Số hóa tài liệu: `docxtemplater`, `pizzip`, `file-saver`, `xlsx`.
- **Backend**:
  - Java 17/21, Spring Boot 3.x.
  - Bảo mật & Phân quyền: Spring Security, JWT stateless, Additive Role-Based Access Control (RBAC).
  - Tầng dữ liệu: Spring Data JPA, Hibernate ORM, Flyway Migration tự động quản lý phiên bản database.
- **Tích hợp liên thông**:
  - Dữ liệu lịch sử sáng kiến được công nhận ở Phân hệ Sáng kiến tự động dùng làm tiêu chuẩn bắt buộc khi viên chức đăng ký danh hiệu *Chiến sĩ thi đua cơ sở (CSTĐCS)* ở Phân hệ Đánh giá & Thi đua.

---

## 2. Phân hệ 1: Quản lý Sáng kiến Cải tiến (Innovation Management)

Phân hệ Sáng kiến quản lý trọn vẹn vòng đời các giải pháp đổi mới giảng dạy, nghiên cứu, quản lý và kỹ thuật trong toàn trường.

```mermaid
flowchart LR
    A[Giảng viên / Tác giả\nNộp hồ sơ sáng kiến] --> B[Quản trị viên Khoa\nSơ loại & Thành lập HĐ Khoa]
    B --> C[Hội đồng Khoa\nChấm điểm & Nhận xét]
    C --> D[Phòng QLKH & HTQT\nTổng hợp & Mở đợt xét duyệt]
    D --> E[Hội đồng Cấp Trường\nThẩm định chéo & Nghiệm thu]
    E --> F[Ban Giám hiệu\nCông nhận Sáng kiến Cấp Cơ sở]
```

### 2.1. Các vai trò & Chức năng chính
1. **Giảng viên / Tác giả (`ROLE_GIANG_VIEN`)**:
   - **Trang chủ Dashboard**: Thống kê số lượng đề tài, tỷ lệ duyệt, biểu đồ phân bổ trạng thái theo năm học.
   - **Sáng kiến của tôi** (`/innovations`): Quản lý danh sách sáng kiến cá nhân / đồng tác giả, theo dõi tiến độ thẩm định theo thời gian thực.
   - **Tạo sáng kiến mới** (`/innovations/create`): Kê khai tên giải pháp, lĩnh vực áp dụng, tỷ lệ đóng góp của từng thành viên, đính kèm thuyết minh và minh chứng ứng dụng.
2. **Thành viên Hội đồng Khoa (`ROLE_HOI_DONG_KHOA`)**:
   - **Chấm điểm & Nhận xét** (`/council/scoring`): Chấm điểm online theo 3 nhóm tiêu chí chuẩn (Tính mới, Tính khả thi, Hiệu quả mang lại) với thang điểm chi tiết.
   - **Kết quả đánh giá** (`/council/evaluations`): Xem bảng tổng hợp kết quả đánh giá của từng đề tài.
3. **Quản trị viên Khoa (`ROLE_QUAN_TRI_VIEN_KHOA`)**:
   - **Danh sách sáng kiến Khoa** (`/faculty/innovations`): Tiếp nhận, kiểm tra hồ sơ hợp lệ, phân loại hoặc yêu cầu bổ sung.
   - **Quản lý Hội đồng Khoa** (`/faculty/councils`): Thành lập hội đồng cơ sở, phân công phản biện, chốt điểm và kết xuất biên bản họp hội đồng khoa.
4. **Phòng Quản lý Khoa học & Hợp tác Quốc tế (`ROLE_QUAN_TRI_VIEN_TRUONG`)**:
   - **Quản lý đợt sáng kiến** (`/innovation-rounds`): Mở đợt đăng ký hàng năm, cấu hình mốc thời gian nộp/chấm điểm, cấu hình các template biểu mẫu.
   - **Danh sách sáng kiến toàn trường** (`/admin/innovations`): Thẩm tra hồ sơ đã qua vòng khoa.
   - **Hội đồng cấp Trường** (`/university/councils`): Tổ chức hội đồng nghiệm thu sáng kiến cấp trường.

---

## 3. Phân hệ 2: Đánh giá & Thi đua - Khen thưởng Viên chức (IUH-EES)

Phân hệ đánh giá và thi đua được thiết kế chuẩn mực theo Nghị định 90/2020/NĐ-CP, Nghị định 48/2023/NĐ-CP và Quy chế thi đua khen thưởng của IUH. Quy trình được chuẩn hóa thành **4 Chặng liên hoàn khép kín**:

```mermaid
sequenceDiagram
    autonumber
    actor GV as Viên chức / Giảng viên
    actor KHOA as Ban Chủ nhiệm Khoa / Viện
    actor CB as Chi bộ Đảng
    actor TRUONG as HĐ TĐ-KT Trường & TC-HC
    
    rect rgb(240, 248, 255)
    Note over GV: CHẶNG 1: KÊ KHAI CÁ NHÂN
    GV->>GV: Tự chấm điểm Mẫu 01/02 & Bổ sung lý lịch Mẫu 09/10
    GV->>KHOA: Nộp hồ sơ tự đánh giá lên Khoa
    end
    
    rect rgb(255, 250, 240)
    Note over KHOA,CB: CHẶNG 2: DUYỆT ĐƠN VỊ & CHI BỘ
    KHOA->>KHOA: Duyệt điểm, kiểm tra minh chứng Mẫu 01/02
    CB->>KHOA: Nhận xét Đảng viên / Quần chúng
    end
    
    rect rgb(245, 255, 250)
    Note over KHOA: CHẶNG 3: ĐÁNH GIÁ & BÌNH XÉT ĐƠN VỊ (UNIFIED MASTER)
    KHOA->>KHOA: Bước 1: Chấm điểm Đơn vị (Mẫu 07 - 100đ, Mẫu 06/08)
    KHOA->>KHOA: Bước 2: Họp bình xét đơn vị (Mẫu 03 - Biên bản họp & kiểm phiếu)
    KHOA->>KHOA: Bước 3: Bình xét danh hiệu & Sinh tự động 5 file hồ sơ
    KHOA->>TRUONG: Nộp Trọn Gói 5 Tài Liệu Cấp Khoa lên Cấp Trường
    end
    
    rect rgb(255, 245, 245)
    Note over TRUONG: CHẶNG 4: HỘI ĐỒNG TRƯỜNG & KHEN THƯỞNG
    TRUONG->>TRUONG: Thẩm định hồ sơ toàn trường (Appraisal Dashboard)
    TRUONG->>TRUONG: Bỏ phiếu kín điện tử CSTĐCS (Voting Room)
    TRUONG->>TRUONG: Ban hành Quyết định khen thưởng chính thức
    end
```

### 3.1. Chi tiết 4 Chặng Nghiệp vụ

#### Chặng 1: Đánh giá Cá nhân
- **Kê khai đánh giá cá nhân** (`/evaluation/my-dossier`):
  - **Mẫu 01**: Áp dụng cho Viên chức quản lý (Trưởng/Phó khoa, Trưởng bộ môn, Giám đốc trung tâm).
  - **Mẫu 02**: Áp dụng cho Viên chức không giữ chức vụ quản lý (Giảng viên, Chuyên viên, Nhân viên).
  - Tự chấm điểm theo các tiêu chí: Chính trị tư tưởng, Đạo đức lối sống, Tác phong lề lối làm việc, Kết quả thực hiện nhiệm vụ được giao.
- **Bổ sung lý lịch cá nhân** (`/evaluation/cv-supplement`):
  - Kê khai cập nhật chức danh, học vị, đào tạo bồi dưỡng, khen thưởng kỷ luật hàng năm (Mẫu 09/10).
- **Tra cứu điều kiện thi đua của tôi** (`/evaluation/my-eligibility`):
  - Tự động kiểm tra điều kiện đạt: Lao động tiên tiến (LĐTT), Chiến sĩ thi đua cơ sở (CSTĐCS), Bằng khen cấp Bộ/UBND Tỉnh, Chiến sĩ thi đua cấp Bộ. Hệ thống tự quét kiểm tra điều kiện tiên quyết (như sáng kiến đã được công nhận ở Phân hệ 1).

#### Chặng 2: Duyệt Hồ sơ Đơn vị & Chi bộ Đảng
- **Duyệt hồ sơ nhân sự** (`/unit/staff-evaluations`):
  - Ban Chủ nhiệm Khoa xem xét điểm tự chấm, duyệt hoặc trả về kèm lý do yêu cầu viên chức bổ sung minh chứng.
- **Nhập hộ hồ sơ nhân sự (Proxy)** (`/unit/proxy-evaluation`):
  - Hỗ trợ nhập liệu giúp các viên chức đặc thù không tiện thao tác máy tính.
- **Nhận xét Chi bộ Đảng** (`/party/evaluation-reviews`):
  - Bí thư/Chi ủy viên Chi bộ nhận xét về phẩm chất chính trị, đạo đức của viên chức là Đảng viên hoặc Quần chúng phục vụ bình xét.

#### Chặng 3: Đánh giá & Bình xét Đơn vị (Trang Hợp nhất Master Workflow)
Đường dẫn: `/unit/quality-evaluation` (tích hợp trọn vẹn cả Mẫu 06-08 và Tờ trình 01).
- **Bước 1: Chấm điểm đơn vị**:
  - Phiếu tự chấm điểm Mẫu 07 (Thang điểm 100 theo QĐ 3122/QĐ-ĐHCN).
  - Báo cáo kết quả hoạt động năm học Mẫu 06 (đơn vị đào tạo) hoặc Mẫu 08 (đơn vị phục vụ).
- **Bước 2: Cuộc họp & Biên bản chung**:
  - Ghi nhận thành phần tham dự cuộc họp cơ sở, ý kiến thảo luận, kết quả biểu quyết (Mẫu 03).
- **Bước 3: Bình xét danh hiệu & Tạo bộ 5 hồ sơ nộp Trường**:
  - Bình xét danh hiệu Tập thể: *Tập thể Lao động Tiên tiến* hoặc *Tập thể Lao động Xuất sắc*.
  - Bình xét danh hiệu Cá nhân: Danh sách LĐTT, CSTĐCS, Khen thưởng cấp cao.

> [!IMPORTANT]
> **Bộ 5 Tài liệu Số hóa Gửi Cấp Trường (Phòng TC-HC tiếp nhận)**:
> Khi hoàn tất Bước 3, Khoa sẽ nộp lên trường đầy đủ 5 file tài liệu:
> 1. **Báo cáo thành tích tập thể**: Số hóa tự động từ template Word (`Mẫu 04` nếu đề nghị LĐTT, `Mẫu 05` nếu đề nghị LĐXS), tự điền số liệu tổ chức, nhiệm vụ và trích xuất lịch sử thi đua nhiều năm.
> 2. **Tờ trình đề nghị thi đua**: Tờ trình 01 do Trưởng đơn vị ký duyệt.
> 3. **Biên bản cuộc họp bình xét thi đua cá nhân**: Biên bản ghi nhận kết quả bỏ phiếu cho từng cá nhân.
> 4. **Biên bản cuộc họp bình xét thi đua tập thể**: Biên bản ghi nhận kết quả bầu chọn danh hiệu cho các bộ môn/tập thể khoa.
> 5. **Bảng tổng hợp danh sách đề nghị khen thưởng**: Bảng số liệu tổng hợp toàn bộ các danh hiệu và hình thức khen thưởng đề xuất.

#### Chặng 4: Hội đồng Cấp Trường & Phòng Tổ chức - Hành chính
- **Thẩm định hồ sơ toàn trường** (`/council/appraisal-dashboard`):
  - Phòng TC-HC và Hội đồng TĐ-KT Trường xem xét hồ sơ của tất cả các Khoa/Phòng/Viện gửi lên, thẩm tra điều kiện kỷ luật, giờ giảng, nghiên cứu khoa học.
- **Bỏ phiếu kín điện tử CSTĐCS** (`/council/voting-room`):
  - Các ủy viên Hội đồng trường thực hiện bỏ phiếu kín online. Hệ thống tự kiểm tra đạt tỷ lệ > 50% hoặc > 70% theo quy chế.
- **Nạp điểm tháng Excel** (`/admin/monthly-ratings`):
  - Định kỳ hàng tháng nạp file kết quả theo dõi giờ làm việc, tiến độ công việc để cộng dồn vào đánh giá cuối năm.
- **Quản lý đợt thi đua** (`/admin/evaluation-periods`):
  - Thiết lập năm học, hạn chót nộp hồ sơ của từng chặng.
- **Ban hành Quyết định khen thưởng** (`/council/decision-issuance`):
  - Tự động sinh quyết định khen thưởng đính kèm danh sách vinh danh, chuẩn bị khen thưởng cấp Trường và lập hồ sơ gửi lên Bộ Công Thương.

---

## 4. Bản đồ Phân quyền & Điều hướng Người dùng (RBAC Matrix)

| Vai trò người dùng | Phân hệ Sáng kiến | Phân hệ Đánh giá & TĐKT | Quyền hạn tiêu biểu |
| :--- | :---: | :---: | :--- |
| **Giảng viên / Viên chức** | Có | Có | Tạo sáng kiến, tự đánh giá Mẫu 01/02, bổ sung Mẫu 09/10, tra cứu điều kiện thi đua. |
| **Thành viên HĐ Sáng kiến Khoa** | Có | - | Chấm điểm sáng kiến cấp cơ sở. |
| **Ban Chủ nhiệm Khoa / Trợ lý Khoa** | Có | Có | Quản lý sáng kiến khoa, duyệt Mẫu 01/02, đánh giá Mẫu 06-08, lập tờ trình, nộp 5 hồ sơ lên trường. |
| **Chi bộ Đảng (Bí thư / Chi ủy viên)** | - | Có | Ghi nhận xét tư tưởng, đạo đức của Đảng viên/Quần chúng. |
| **Hội đồng TĐ-KT Cấp Trường** | Có | Có | Nghiệm thu sáng kiến trường, thẩm định hồ sơ thi đua, bỏ phiếu kín điện tử. |
| **Phòng TC-HC / Quản trị Trường** | Có | Có | Quản lý đợt thi đua, nạp điểm tháng, ban hành quyết định khen thưởng. |
| **Quản trị viên Hệ thống (Admin)** | Có | Có | Quản lý tài khoản, đơn vị, sao lưu CSDL, xem nhật ký kiểm toán. |

---

## 5. Cấu trúc Mã nguồn Dự án (Project Structure)

```
d:\KLTN\
├── Backend\KLTN-BE\
│   ├── src\main\java\fit\iuh\
│   │   ├── evaluation\          # Nghiệp vụ Đánh giá & TĐKT (Dossier, Proposal, Rating, Period)
│   │   │   ├── controller\      # REST Endpoints (DossierController, EmulationProposalController...)
│   │   │   ├── dto\             # Request/Response DTOs (hỗ trợ 5 file nộp trường & collective report)
│   │   │   ├── entity\          # JPA Entities (PersonalDossier, EmulationDossier, EvaluationPeriod...)
│   │   │   ├── repository\      # Spring Data Repositories
│   │   │   └── service\         # Business Logic & Migration Service
│   │   ├── innovation\          # Nghiệp vụ Sáng kiến (Innovation, Round, Scoring, Council)
│   │   ├── security\            # JWT, UserDetails, SecurityConfig
│   │   └── shared\              # Role utilities, exceptions, common pagination
│   └── src\main\resources\
│       ├── application.properties
│       └── db\migration\        # Các file Flyway SQL versioned (V1 -> V2.3)
└── Frontend\KLTN-FE\
    ├── public\templates\        # Template Word docx mẫu (Mẫu 04, Mẫu 05, Mẫu 07, Tờ trình 01...)
    ├── src\
    │   ├── layouts\             # Sidebar.tsx (có bộ chuyển mạch Sáng kiến / Đánh giá & Dropdown)
    │   ├── pages\
    │   │   ├── UnitEvaluationProposalMasterPage.tsx  # Trang Hợp nhất Đánh giá & Bình xét đơn vị
    │   │   ├── StaffEvaluationsPage.tsx              # Duyệt Mẫu 01/02 đơn vị
    │   │   ├── AppraisalDashboardPage.tsx            # Thẩm định Hội đồng Trường
    │   │   ├── VotingRoomPage.tsx                    # Bỏ phiếu kín điện tử
    │   │   └── ...                                   # Các màn hình Sáng kiến & Cá nhân
    │   ├── services\            # Axios API Clients
    │   └── context\             # AuthContext, Role management
```

---

## 6. Hướng dẫn Vận hành Khuyến nghị
1. **Kiểm tra trạng thái hệ thống**:
   - Backend API: `http://localhost:8080/swagger-ui/index.html` hoặc kiểm tra port `8080`.
   - Frontend UI: `http://localhost:5173`.
2. **Quy tắc an toàn mã nguồn**:
   - Toàn bộ các cải tiến hiện tại đang được duy trì tại máy local trên nhánh `integrate/full_v1` theo đúng yêu cầu bảo mật kiểm thử nội bộ.

