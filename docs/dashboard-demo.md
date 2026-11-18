# Dashboard và dữ liệu trình diễn

Dashboard giữ 4 số liệu: hồ sơ đã nộp, chờ Khoa, chờ phiếu Trường, đã công nhận. Hồ sơ không chấm điểm có số đếm riêng. Hai biểu đồ cột ngang thể hiện tiến độ theo khoa và bước xử lý; bấm vào cột để mở danh sách cùng bộ lọc. Kết quả Khoa chưa đóng hội đồng được ghi rõ là tạm tính.

Thống kê tính trên toàn bộ dữ liệu phù hợp bộ lọc, không phụ thuộc trang danh sách. Máy chủ kiểm tra quyền toàn trường, khoa của mình và cá nhân. Thành viên hội đồng có danh sách phân công, chọn hội đồng và xem phiếu riêng.

## Biểu quyết cấp Trường

- Mỗi đợt có một hội đồng Trường. Hồ sơ có chấm điểm, đã được hội đồng Khoa đóng và thông qua sẽ tự chuyển sang hội đồng Trường.
- Tác giả và đồng tác giả liên kết tài khoản bị loại khỏi người bỏ phiếu và mẫu số.
- Mỗi thành viên hợp lệ gửi một phiếu; không đồng ý phải ghi lý do. Phiếu không được sửa.
- Đạt (`TRUONG_APPROVED`, "Trường đạt – chờ công bố") khi `2 × số phiếu đồng ý > số thành viên hợp lệ`. Ví dụ 5 thành viên cần 3 phiếu, 4 thành viên cũng cần 3 phiếu.
- Công bố tự động: job 0h hằng ngày (và lúc khởi động) chuyển hồ sơ "Trường đạt" sang "Đã công nhận" (`FINAL_APPROVED`) khi giai đoạn Công bố của đợt đã bắt đầu; cùng job chuyển đợt đã quá ngày kết thúc sang `COMPLETE`.
- Từ chối khi ngay cả các phiếu còn lại đồng ý cũng không thể vượt 50%. Không có thành viên hợp lệ thì chặn biểu quyết để điều chỉnh hội đồng.
- Khóa danh sách thành viên sau phiếu đầu tiên. Khóa hàng hội đồng, chỉ mục duy nhất và transaction ngăn phiếu trùng khi gửi đồng thời. Phiếu và nhật ký `admin_audit_event` cùng transaction; lý do nằm trong `reviews`.
- Chỉ đóng hội đồng Trường khi không còn hồ sơ có chấm điểm đang chờ Khoa hoặc Trường xử lý. Hồ sơ chưa từng vào hội đồng Khoa (ví dụ khoa không lập hội đồng) không chặn việc đóng.
- API duyệt/công bố trực tiếp trước đây không còn chốt kết quả cấp Trường. Áp dụng migration `V2_11__school_innovation_votes.sql` khi cập nhật database hiện có.

## Bộ demo đã tạo

| Nội dung | Số lượng |
| --- | ---: |
| Sáng kiến | 30 |
| Khoa CNTT, Cơ khí, Điện - Điện tử | 10/khoa |
| Có chấm điểm / chỉ theo dõi | 24 / 6; mỗi khoa 8 / 2 |
| Đợt: đã kết thúc, đang chấm Khoa, đang biểu quyết Trường | 10/đợt |
| Hội đồng Khoa / Trường | 9 / 3 |
| File Word Mẫu 1 / Mẫu 2 | 30 / 30 |
| Minh chứng PNG có thể tải | 30 |

Mẫu 1 dùng template thư viện `54a088e1-b483-4fa6-8526-cdd7d0d45f6b`, phiên bản 13. Mẫu 2 dùng `e6d4ceed-0931-427d-9455-4b5b03bad552`, phiên bản 7. Giữ nguyên schema đã cấu hình, file biên dịch và SHA-256. Các bản sao của từng đợt chỉ tồn tại trong môi trường demo. Chữ ký tùy chọn để trống.

Database `kltn_dashboard_demo` chạy trong container `kltn-dashboard-demo-db`, PostgreSQL tại `127.0.0.1:55433`; API `http://localhost:8098`; bucket `kltn-dashboard-demo`; Redis database 6. Frontend demo tại `http://localhost:5198`. Ngày các giai đoạn tương đối với ngày chạy seed.

Tài khoản dùng mật khẩu **Demo@2026**:

| Đăng nhập | Vai trò |
| --- | --- |
| `demo.admin` | Quản trị, thành viên 3 hội đồng Khoa và 2 hội đồng Trường |
| `demo.qlkh` | QLKH |
| `demo.reviewer-0-0`, `demo.reviewer-1-0`, `demo.reviewer-2-0` | Quản trị 3 khoa |
| `demo.author-0-0`, `demo.author-1-0`, `demo.author-2-0` | Tác giả mỗi khoa |
| `demo.school-0` | Chủ tịch Trường |
| `demo.school-1` đến `demo.school-4` | Thành viên Trường |

Danh sách đầy đủ nằm trong `demo-output/manifest.json`.

## Tự thực hiện luồng bằng demo.admin

1. Mở **http://localhost:5198/council/scoring**, đăng nhập `demo.admin` / `Demo@2026`.
2. Trong **Hội đồng được phân công**, lần lượt chọn 3 hội đồng Khoa của **DEMO - Đợt đang chấm Khoa**. Có 7 hồ sơ cần bạn chấm: CNTT 2, Cơ khí 3, Điện - Điện tử 2. Hai thành viên khác đã có phiếu 90 điểm; tài khoản của bạn chưa chấm.
3. Bấm **Chấm điểm**, chọn một mức cho mỗi tiêu chí (ví dụ 30 + 20 + 40 = 90), bấm **Lưu phiếu**. Khi chấm đủ hồ sơ của khoa, bấm **Đóng hội đồng Khoa**. Hồ sơ đạt tự chuyển sang hội đồng Trường cùng đợt.
4. Sau khi đóng đủ 3 hội đồng Khoa, bấm **Chuẩn bị vòng Trường**. Chỉ trong profile demo, thao tác này chuyển lịch sang giai đoạn Trường hợp lệ và tạo 2 phiếu đồng ý mẫu từ 2 thành viên khác qua API biểu quyết hiện có. Không cho phép chuyển sớm khi Khoa chưa đóng đủ.
5. Trang tự chọn **Hội đồng Trường - Đợt thực hành Khoa đến Trường**. Bấm **Biểu quyết → Đồng ý → Gửi phiếu**. Phiếu của bạn là phiếu thứ 3/5, hồ sơ được công nhận ngay. Có thể chọn Không đồng ý và ghi lý do để thử trạng thái còn chờ các thành viên khác.

Bạn cũng có thể chọn **Hội đồng Trường - DEMO - Đợt đang biểu quyết Trường** để thử riêng bước biểu quyết trên hồ sơ đã qua Khoa.

Muốn làm lại luồng thực hành, chạy `python scripts/seed_dashboard_demo.py reset-flow`. Lệnh chỉ đặt lại 7 hồ sơ thực hành và hội đồng của đợt này, xóa điểm/phiếu thực hành đã tạo và cache hội đồng trong Redis database 6; giữ 30 sáng kiến và 60 file Word. SQL riêng: `src/main/resources/sql/seed_dashboard_flow.sql`. Lệnh cần container Redis tên `redis`.

## Dựng nhanh sau khi clone

Cần Docker, Java 21, Python. Tại `KLTN-BE` chạy `.\scripts\demo-setup.ps1` (hoặc `python scripts/seed_dashboard_demo.py bootstrap`). Lệnh bật Redis/MinIO/Postgres demo, khởi động API cổng 8098, nạp 30 sáng kiến, tạo 60 file Word rồi kiểm tra. Template Word lấy từ `scripts/demo-seed/` nên không cần database nguồn. Sau đó chạy frontend theo lệnh in ra cuối.

## Tạo lại và chạy

Yêu cầu Java 21, Docker, MinIO và Redis đang chạy; Python có `psycopg2`, `minio`, `urllib3`; các thư viện Maven đã tải. Chạy tại `KLTN-BE`:

```powershell
.\mvnw.cmd -q -DskipTests compile
python scripts/seed_dashboard_demo.py prepare
python scripts/seed_dashboard_demo.py up
# Đợi backend khởi động xong; xem demo-output/backend.log.
python scripts/seed_dashboard_demo.py import
python scripts/seed_dashboard_demo.py generate
python scripts/seed_dashboard_demo.py verify
python scripts/seed_dashboard_demo.py upgrade-rules
python scripts/check_scoring_rules.py
python scripts/check_dashboard_demo.py
```

`prepare` chỉ đọc database/bucket nguồn theo `application-dev.yaml` hoặc biến `SOURCE_DB_*`, `SOURCE_MINIO_*`; không in thông tin xác thực. Lệnh `import` chỉ ghi database demo đã chốt tên và bucket riêng. SQL ở `src/main/resources/sql/seed_dashboard_demo.sql`, có transaction và kiểm tra `current_database()`. Chạy lại chỉ thay các ID cố định của bộ demo, giữ dữ liệu ngoài bộ này; file Word/minh chứng cũ thuộc bộ demo được dọn sau khi SQL commit. Không chạy seed cũ `seed_all_tables.sql` cho bộ demo này.

Khi sửa Java, dừng API demo trước khi compile rồi khởi động lại:

```powershell
python scripts/seed_dashboard_demo.py stop
.\mvnw.cmd -q -DskipTests compile
python scripts/seed_dashboard_demo.py up
```

Tại `KLTN-FE`, mở terminal riêng:

```powershell
$env:VITE_API_BASE_URL='http://localhost:8098'
$env:VITE_DEMO_MODE='true'
npm run dev -- --host 127.0.0.1 --port 5198 --strictPort
```

SQL cần schema Hibernate hiện tại và các file template kèm `demo-output/templates.json`; dùng script import để sao chép các object đúng bucket. Chỉ import SQL sẽ chưa tạo file Word: chạy thêm `generate`. Lệnh này chỉ hoạt động trong profile `demo`, kiểm tra tên database/bucket rồi sử dụng bộ điền Word hiện có, không thay quy tắc tạo tài liệu của hệ thống chính.

## Kiểm tra

```powershell
.\mvnw.cmd -q '-Dtest=SchoolVotingTest,CouncilServiceStage*Test,CouncilWorkflowPersistenceTest,SchoolInnovationDecisionTest,CouncilProgressTest,DatabaseSeedRunnerTest' -Dsurefire.useManifestOnlyJar=false test
```

`check_dashboard_demo.py` kiểm tra quyền, bộ lọc, tổng chart khớp danh sách qua nhiều trang, tải 60 DOCX và 30 PNG, gửi phiếu đồng thời, khóa thành viên, công nhận/từ chối và nhật ký. Các phiếu tạo để kiểm tra được phục hồi sau đó. Kết quả lưu tại `demo-output/acceptance-report.json`.

`python scripts/check_demo_admin_flow.py` kiểm tra trọn luồng với `demo.admin`: chấm 7 hồ sơ, đóng 3 Khoa, tự chuyển Trường, chuyển giai đoạn demo, gửi phiếu quyết định, đóng Trường. Kết quả: `demo-output/admin-flow-report.json`; dữ liệu thực hành được đặt lại để người dùng tự làm sau khi kiểm tra.

Lưu ý bộ test cũ: `DatabaseSeedRunnerTest` từng chứa kết nối database ngoài và TRUNCATE toàn bộ bảng. Đã chuyển sang opt-in bằng `RUN_LEGACY_SEED_TEST=true` và chỉ chấp nhận database cục bộ tên `kltn_seed_test`. Lần kiểm tra tổng đã gặp lỗi constraint trong transaction seed cũ và rollback; không có commit từ lần chạy đó. Các lỗi kiến trúc và kiểm tra đề xuất thi đua của bộ test tổng nằm ngoài thay đổi dashboard.

## Bộ điểm và giao diện chấm

Mặc định dùng bản dữ liệu 142/QĐ-ĐHCN đã đối chiếu với dữ liệu cũ: Tính mới 30, Tính khả thi 30, Tính hiệu quả 40. Mỗi tiêu chí chọn **một mức**; ngưỡng đạt mặc định 80. Các bộ cũ dạng cộng mục con vẫn dùng chế độ `SUM`.

**Quản lý đợt sáng kiến → Thư viện bộ điểm** cho phép thêm bộ mới, tạo bộ mới từ bộ có sẵn, chỉnh bộ chưa dùng, đặt mặc định và ngừng dùng bộ không phải mặc định. Bộ đã có đợt sử dụng được khóa chỉnh sửa. Mỗi đợt nhận một bản sao; đổi thư viện hoặc bộ mặc định không thay đổi điểm/quy tắc của đợt đã tạo. Khi tạo hoặc sửa đợt nháp chưa sử dụng, có thể chỉnh tiêu chí và ngưỡng đạt riêng.

Chi tiết sáng kiến → **Nhận xét đánh giá** hiển thị thành viên thực tế, vai trò, điểm từng tiêu chí, nhận xét, thời gian, trạng thái chưa gửi và kết quả tạm tính; vòng Trường hiển thị phiếu đồng ý/không đồng ý riêng. Tác giả/đồng tác giả không tự chấm. Quản trị Khoa theo dõi tiến độ các hồ sơ đúng khoa; chỉ thành viên thực sự được phân công mới có thao tác chấm.

`upgrade-rules` chỉ cập nhật các ID bộ demo và đặt lại luồng thực hành; giữ 60 Word. Chạy sau khi backend demo đã khởi động để bộ 142 mặc định được khởi tạo. File chuẩn: `src/main/resources/scoring/default-142.json`; migration: `V2_12__reusable_scoring_rules.sql`. Profile demo dùng Hibernate update; script nâng cấp áp dụng migration vào **database demo**. Khi đưa lên môi trường khác, áp dụng migration theo quy trình của môi trường đó, không chạy seed demo vào database thật.

`check_scoring_rules.py` xác minh bộ 142, tạo/sửa/đặt mặc định/ngừng dùng, khóa bộ đã dùng, bản sao đợt, lọc hội đồng có phân trang, quyền xem khác khoa và tiến độ Khoa; dọn đúng các ID tạm sau khi chạy. Báo cáo: `demo-output/scoring-rules-report.json`.
