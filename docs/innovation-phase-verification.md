# Kiểm tra giai đoạn đợt sáng kiến

Ngày xác minh: 04/11/2026, múi giờ `Asia/Ho_Chi_Minh`.

## Quy tắc thực thi

| Giai đoạn | Nộp hồ sơ | Tạo/sửa/xóa điểm |
| --- | --- | --- |
| Tiếp nhận | Cho phép trong ngày bắt đầu đến hết ngày kết thúc | Khóa |
| Chấm cấp Khoa | Khóa | Chỉ hội đồng cấp Khoa |
| Chấm cấp Trường | Khóa | Chỉ hội đồng cấp Trường |
| Công bố | Khóa | Khóa, kể cả phiếu chấm đã tồn tại |
| Chưa mở, hết đợt, khoảng trống không được gia hạn | Khóa | Khóa |

- Cờ nộp quá hạn chỉ áp dụng trước khi bắt đầu chấm điểm/công bố, không vượt deadline ràng buộc hoặc ngày kết thúc đợt.
- Deadline ràng buộc và nộp quá hạn không được bật cùng lúc trên một giai đoạn.
- Lịch phải theo thứ tự tiếp nhận, chấm điểm, công bố; các giai đoạn không chồng ngày.
- Backend kiểm tra mọi đường nộp: tạo mới với `SUBMIT`, cập nhật với `SUBMIT`, nộp bản nháp. Cả ba đường tạo/sửa/xóa điểm cũng kiểm tra giai đoạn.
- `innovationRoundId` được gửi và lưu theo lựa chọn khi tạo. Hồ sơ đã gắn đợt không được chuyển sang đợt khác để vượt hạn.
- `GET /api/innovation-rounds/{id}/operation-window` trả ngày máy chủ và quyền nộp/chấm theo từng cấp, không cache. FE cập nhật định kỳ và kiểm tra lại trước khi gửi thao tác.

## Kết quả

123 ca kiểm thử BE đạt: 116 ca unit/regression và 7 ca tích hợp database PostgreSQL được cấu hình trong dự án. Dữ liệu tạm của các ca tích hợp được rollback; các runner khởi tạo tài khoản và sửa constraint được mock trong bài test.

Ca tích hợp xác minh lưu hồ sơ đúng đợt khi có nhiều đợt mở, nộp hồ sơ qua cả ba API nghiệp vụ, tạo/sửa/xóa điểm, giữ nguyên phiếu khi thao tác bị chặn và kiểm tra lịch hai đợt mẫu đang lưu.

FE build đạt. Kiểm thử trình duyệt với API giả lập xác minh khóa nộp ở đợt đang chấm, truyền đúng ID đợt khi nộp, khóa nút chấm khi công bố và chặn lưu khi giai đoạn đổi trong lúc đang mở hộp thoại chấm điểm.

## Hai đợt đang giữ trong database

Cả hai đợt đều `OPEN`, dùng quyết định và bộ tiêu chí 100 điểm có sẵn. Không xóa biểu mẫu hoặc hội đồng cũ. Không còn hồ sơ, tài khoản, hội đồng tạm có tiền tố `PHASE_IT_` / `phase-it-` sau kiểm thử.

| Đợt | Tiếp nhận | Chấm Khoa | Chấm Trường | Công bố |
| --- | --- | --- | --- | --- |
| Đợt 1, 2026-2027 | 14/10–27/10/2026 | 28/10–10/11/2026 | 11/11–17/11/2026 | 18/11–25/11/2026 |
| Đợt 2, 2026-2027 | 03/11–17/11/2026 | 18/11–01/12/2026 | 02/12–15/12/2026 | 16/12–24/12/2026 |

- Đợt 1: `6d11364f-0ec8-45f1-87ae-04f649fd9959`, đang chấm cấp Khoa tại ngày xác minh.
- Đợt 2: `776fdbcd-8d1a-5094-987e-e4fe18631dde`, đang tiếp nhận tại ngày xác minh.
- Bản sao dữ liệu trước khi sửa: `%TEMP%/kltn-phase-data-backup-20261104-023753.json`.

## Chạy lại

Unit/regression, không chạy bài tích hợp database:

```powershell
.\mvnw.cmd '-Dtest=InnovationScheduleTest,InnovationRoundScheduleValidationTest,InnovationServiceTest,CouncilServiceStage*Test' test
```

Tích hợp database thật, dữ liệu ca kiểm thử được rollback:

```powershell
.\mvnw.cmd '-Dtest=InnovationPhaseDatabaseIT' '-Dkltn.database.tests=true' test
```

Thêm `-Dkltn.seeded.round.tests=true` ngay sau khi tạo hai lịch mẫu để kiểm tra một đợt đang tiếp nhận và một đợt đang chấm Khoa. Ca này kiểm tra trạng thái tại ngày chạy; sau khi lịch đã chuyển giai đoạn thì phải đối chiếu lại theo ngày thực tế.

Script `scripts/seed-phase-demo.py` chỉ đọc khi không có `--apply`. Khi ghi, script tạo backup, dùng transaction, từ chối sửa các đợt đã có hồ sơ/hội đồng/biểu mẫu và không xóa các đợt ngoài phạm vi. Chạy từ thư mục BE, cần Python và `psycopg2`:

```powershell
python -X utf8 scripts/seed-phase-demo.py --apply --repair-round 6d11364f-0ec8-45f1-87ae-04f649fd9959
```
