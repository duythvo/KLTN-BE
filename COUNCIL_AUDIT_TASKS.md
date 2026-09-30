# HỒ SƠ CÔNG VIỆC — KIỂM TRA & SỬA MODULE HỘI ĐỒNG (KLTN-BE)

> File này ghi lại **toàn bộ task của các giai đoạn** (GĐ1 → GĐ4) của đợt kiểm tra module Hội đồng.
> Các giai đoạn sau sẽ được **ghi tiếp vào file này** để có thể đọc lại về sau.
> **TRẠNG THÁI: GĐ1 ✅ — GĐ2 ✅ — GĐ3 ✅ — GĐ4 ✅ (102/102) — Tối ưu Performance ✅ (108/108).**
>
> - Project: `D:\KLTN\Backend\KLTN-BE` (Spring Boot 4 + PostgreSQL/Neon + Redis + MinIO)
> - Lệnh build/test: `mvn -q -DskipTests compile`, `mvn test`, `mvn -q test -Dtest=<TestClass>`
> - Quy ước: mỗi giai đoạn chia task nhỏ, **phải `mvn test` xanh trước khi sang giai đoạn sau**.

---

## QUYẾT ĐỊNH CỦA NGƯỜI DÙNG (không thay đổi)

| # | Vấn đề | Quyết định |
|---|--------|-----------|
| 1 | Phạm vi | Làm **toàn bộ GĐ1 → GĐ4** |
| 2 | Sửa/xóa điểm (T2.4/T2.5) | **Chủ điểm** sửa/xóa phiếu của mình; **Thư ký/Chủ tịch HĐ** được xóa phiếu của thành viên khác (chỉ định vị qua `CouncilRole.THU_KY/CHU_TICH` trong cùng council) |
| 3 | Secrets (T3.8) | Chuyển sang env `${DB_PASSWORD:...}` / `${JWT_SIGNER_KEY:...}` **nhưng GIỮ default** để chạy local không đổi |
| 4 | DELETE council (T2.7) | **Soft delete**: chuyển `status = CANCELLED`, KHÔNG xóa vật lý, giữ toàn bộ thành viên/phân công/điểm |
| 5 | Scope HĐ cấp Khoa (T3.2/T3.3) | **Chặt**: xem = thành viên HĐ hoặc cùng khoa (+global); quản lý = TRUONG_KHOA/QTV_KHOA cùng khoa (+global QLKH/QTV HT) |
| 6 | HĐ cấp Trường (T3.2/T3.3) | **Mọi user vai trò hội đồng đều xem được**; chỉ QLKH / Chủ tịch HĐ Trường / QTV HT quản lý |
| 7 | Migration DB (T3.6/T3.7) | Assistant **tự chạy SQL qua JDBC** (creds từ `application.yaml`) — đã chạy thành công |

---

## BIỂU MẪU TRẠNG THÁI (STATE)

- `CouncilStatus { NEW, IN_PROGRESS, COMPLETED, CANCELLED }`
  - `NEW → IN_PROGRESS → COMPLETED`
  - `NEW / IN_PROGRESS → CANCELLED` (hủy); `IN_PROGRESS → NEW` (gỡ hết sáng kiến)
  - `COMPLETED`, `CANCELLED` = terminal (không chuyển tiếp)
- `InnovationStatus` (liên quan): `… PENDING_KHOA_REVIEW, KHOA_APPROVED, KHOA_REJECTED, PENDING_TRUONG_REVIEW, TRUONG_APPROVED, TRUONG_REJECTED …`
- `CouncilRole { CHU_TICH, THU_KY, UY_VIEN }`, `ReviewCouncilLevelEnum { KHOA, TRUONG }`
- Vai trò JWT (hardcode trong `@PreAuthorize`, `authorityPrefix ""` — xem `fit/iuh/constant/PredefinedRole.java`):
  `TRUONG_KHOA`, `QUAN_TRI_VIEN_KHOA`, `QUAN_TRI_VIEN_HE_THONG`, `TV_HOI_DONG`, `THU_KY`,
  `QUAN_TRI_VIEN_QLKH_HTQT`, `TV_HOI_DONG_TRUONG`, `CHU_TICH_HD_TRUONG`

---

# GIAI ĐOẠN 1 — SỬA LỖI LOGIC (✅ HOÀN TẤT)

**Kết quả:** 24/24 test mới pass; toàn bộ `mvn test` = **32/32 pass, BUILD SUCCESS**.

| Task | Nội dung | Trạng thái |
|------|----------|-----------|
| T1.1 | Thêm mã lỗi `ErrorCode.java` 1029–1043: `COUNCIL_STATUS_INVALID(1029)`, `INNOVATION_NOT_ASSIGNED_TO_COUNCIL(1030)`, `SCORE_OUT_OF_RANGE(1031)`, `COUNCIL_COMPLETED_CANNOT_MODIFY(1032)`, `DUPLICATE_ROLE_IN_COUNCIL(1033)`, `COUNCIL_MEMBER_HAS_SCORES(1034)`, `COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE(1035)`, `DUPLICATE_INNOVATION_IN_REQUEST(1036)`, `COUNCIL_MEMBER_ROLE_NOT_ALLOWED(1037)`, `COUNCIL_MEMBER_DEPARTMENT_MISMATCH(1038)`, `COUNCIL_FINISH_AT_INVALID(1039)` | ✅ |
| T1.2 | Cache `@Cacheable("councils")` bổ sung `status`, `keyword`, `active` vào key | ✅ |
| T1.3 | `scoreInnovation`: guard trạng thái council + sáng kiến thuộc council + điểm 0–100; `CouncilScoreRequest` thêm `@Min(0)/@Max(100)` | ✅ |
| T1.4 | `removeInnovationFromCouncil`: xóa điểm, revert status (`PENDING_KHOA_REVIEW→SUBMITTED`, `PENDING_TRUONG_REVIEW→KHOA_APPROVED`), HĐ hết sáng kiến → `NEW`, chặn khi `COMPLETED` | ✅ |
| T1.5 | `getCouncilInnovations`: tính avg theo council bằng **batch 1 query** (không N+1); keyword hoạt động | ✅ |
| T1.6 | `getCouncilResults`: chỉ tính điểm của sáng kiến **thực sự được phân công** vào HĐ | ✅ |
| T1.7 | `assignInnovationsToCouncil`: validate id trùng lặp + `existsElsewhere(...)` chặn cùng cấp/đợt (query mới trong `CouncilInnovationRepository`) | ✅ |
| T1.8 | `removeMember`: chặn khi thành viên đã có điểm / council terminal (tránh orphanRemoval mất dữ liệu) | ✅ |
| T1.9 | `addMember` + helper `validateMemberEligibility`: vai trò HĐ đúng cấp, không trùng CHU_TICH/THU_KY, cùng khoa, **COI** (không được là tác giả/đồng tác giả của sáng kiến đã phân công) | ✅ |
| T1.10 | Helper `validateRoundForCouncil`, `validateFinishAt` (finishAt phải ở tương lai) | ✅ |
| T1.11 | `saveCouncilWithUniqueCode`: `saveAndFlush` + retry sinh lại mã tối đa 3 lần khi bị trùng race (`DataIntegrityViolationException`) | ✅ |
| T1.12 | `CouncilController.buildPageable` size ≤ 100; `CouncilRepository.escapeLike` + `sanitizeKeyword` chống wildcard ILIKE | ✅ |
| T1.13 | Test mới `CouncilServiceStage1Test` (24 test) + sửa bug có sẵn `InnovationServiceTest` (`UnnecessaryStubbingException`, 3/3) | ✅ |

**File chính:** `src/main/java/fit/iuh/service/council/impl/CouncilServiceImpl.java`

---

# GIAI ĐOẠN 2 — ĐÓNG VÒNG ĐỜI NGHIỆP VỤ (✅ HOÀN TẤT)

**Kết quả:** `CouncilServiceStage2Test` = **29/29 pass**; toàn bộ `mvn test` = **61/61 pass, BUILD SUCCESS**.

**Quyết định T2.7:** `DELETE /councils/{id}` = **soft delete → `CANCELLED`**, giữ nguyên thành viên + phân công + phiếu điểm (verify bằng test `verify(..., never()).delete(...)`).

| Task | Nội dung | Endpoint mới | Trạng thái |
|------|----------|--------------|-----------|
| T2.1 | State machine `assertStatusTransition` áp vào `updateCouncil`: chặn sửa HĐ terminal, chặn set trạng thái tùy ý, validate `finishAt` | `PUT /{id}` | ✅ |
| T2.2 | `completeCouncil`: yêu cầu ≥1 phân công **và mọi sáng kiến đã đủ số thành viên chấm** (thiếu → `COUNCIL_INNOVATION_NOT_ALL_SCORED` 1041 kèm số lượt còn thiếu; HĐ trống → `COUNCIL_HAS_NO_INNOVATION` 1042) | `POST /{id}/complete` | ✅ |
| T2.3 | `decideInnovation`: chỉ khi HĐ `COMPLETED`; cấp Khoa `PENDING_KHOA_REVIEW→KHOA_APPROVED/KHOA_REJECTED`, cấp Trường `PENDING_TRUONG_REVIEW→TRUONG_APPROVED/TRUONG_REJECTED`; lặp → `INNOVATION_ALREADY_DECIDED` 1043. **Luồng §3.2 PROJECT_CONTEXT đã thông suốt** | `POST /{id}/innovations/{innovationId}/decision` | ✅ |
| T2.4 | `updateScore`: chỉ **chủ điểm**, 0–100, chặn HĐ terminal (`loadScoreInCouncil`) | `PUT /{id}/innovations/{iId}/scores/{scoreId}` | ✅ |
| T2.5 | `deleteScore`: chủ điểm **hoặc** Thư ký/Chủ tịch HĐ cùng council | `DELETE .../scores/{scoreId}` | ✅ |
| T2.6 | `getInnovationScores`: toàn bộ phiếu chấm của 1 sáng kiến | `GET .../scores` | ✅ |
| T2.7 | `deleteCouncil` → soft delete `CANCELLED`, không xóa bản ghi nào | `DELETE /{id}` | ✅ |
| T2.8 | Interface `CouncilService` + Swagger (`@Operation`, `@ApiResponses`) cho 6 endpoint mới | — | ✅ |
| T2.9 | Test `CouncilServiceStage2Test` (29 test) | — | ✅ |

**Mã lỗi bổ sung GĐ2 (1040–1046):** `COUNCIL_STATUS_TRANSITION_INVALID(1040)`, `COUNCIL_INNOVATION_NOT_ALL_SCORED(1041)`, `COUNCIL_HAS_NO_INNOVATION(1042)`, `INNOVATION_ALREADY_DECIDED(1043)`, `SCORE_NOT_EXISTED(1044)`, `SCORE_ACCESS_DENIED(1045)`, `COUNCIL_NOT_COMPLETED(1046)`.

**DTO mới:** `dto/request/council/CouncilDecisionRequest.java` (record `decision` = `APPROVED|REJECTED`, `note`), `dto/response/council/CouncilDecisionResponse.java`.

**Repository bổ sung:** `ReviewScoreRepository.countByCouncilMember_Council_IdAndInnovation_Id`, `findByCouncilMember_Council_IdAndInnovation_Id`.

---

# GIAI ĐOẠN 3 — BẢO MẬT & DATABASE (✅ HOÀN TẤT)

> Mục tiêu: scope theo khoa, chống IDOR, DB constraints, `@Version`, secrets ra env.

**Kết quả:** `CouncilServiceStage3Test` = **16/16** + `GlobalExceptionHandlerTest` = **1/1**;
toàn bộ `mvn test` = **78/78 pass, BUILD SUCCESS**.

**Quyết định người dùng cho GĐ3:**
1. Scope HĐ cấp Khoa (chống IDOR): **chặt** — xem/quản lý chỉ cho thành viên HĐ + cùng khoa + `QUAN_TRI_VIEN_QLKH_HTQT`/`QUAN_TRI_VIEN_HE_THONG`.
2. HĐ cấp Trường: mọi user có vai trò hội đồng đều **xem** được; chỉ QLKH / Chủ tịch HĐ Trường / QTV HT được **quản lý**.
3. Migration DB: assistant tự chạy SQL 1 lần qua **JDBC** (creds từ `application.yaml`, driver postgresql 42.7.11 trong `.m2`; không có `psql`).

| Task | Nội dung | Trạng thái |
|------|----------|-----------|
| T3.1 | `ErrorCode` mới: `COUNCIL_ACCESS_DENIED(1047, FORBIDDEN)`, `COUNCIL_MANAGE_DENIED(1048, FORBIDDEN)`, `CONCURRENT_MODIFICATION(1049, CONFLICT)`, `COUNCIL_DEPARTMENT_SCOPE_DENIED(1050, FORBIDDEN)` | ✅ |
| T3.2 | **Scope xem** `assertCanView` (helper `hasAnyRole/isGlobalUser/sameDepartment`): global → qua; HĐ cấp Trường → qua; HĐ cấp Khoa → thành viên HĐ hoặc cùng khoa, sai → 1047. Áp cho `getCouncil`, `getCouncilInnovations`, `getCouncilResults`, `getInnovationScores`. (`scoreInnovation`/`getMyCouncils` đã tự scope qua membership) | ✅ |
| T3.3 | **Scope quản lý** `assertCanManage`: global → qua; cấp Trường → chỉ `CHU_TICH_HD_TRUONG`; cấp Khoa → `TRUONG_KHOA`/`QUAN_TRI_VIEN_KHOA` **và cùng khoa** (sai → 1048). Áp cho `updateCouncil`, `addMember`, `removeMember`, `assignInnovationsToCouncil`, `removeInnovationFromCouncil`, `completeCouncil`, `decideInnovation`, `deleteCouncil` (đặt ngay sau khi load council). `createDepartmentCouncil`: creator khác khoa → 1050; `createSchoolCouncil`: thiếu role cấp Trường → 1048 | ✅ |
| T3.4 | `searchCouncils` (native query + countQuery) thêm `viewerId`/`viewerDepartmentId`/`viewerIsGlobal`: user không phải global chỉ thấy HĐ cùng khoa + HĐ mình là thành viên + mọi HĐ cấp Trường. Cache key `@Cacheable("councils")` thêm principal qua `T(SecurityContextHolder)...?.getName() ?: 'anon'` → không leak cache giữa user (có test reflection xác nhận) | ✅ |
| T3.5 | `@Version Long version` trên `Council` (cột `version`); `GlobalExceptionHandler` thêm handler `OptimisticLockingFailureException`/`jakarta.persistence.OptimisticLockException` → 1049 / HTTP 409 | ✅ |
| T3.6 | **Migration JDBC đã chạy thành công** (20 statement, idempotent): unique `uk_council_member_user(council_id,user_id)`, unique `uk_review_score_member_innovation(council_member_id,innovation_id)` (có kiểm tra trùng trước), index `idx_review_score_member_innovation`, tạo/bổ sung bảng `review_score`, thêm `councils.version` + backfill 0. Script: `src/main/resources/sql/migration_council_stage3.sql` (chạy TRƯỚC khi boot app với entity mới) | ✅ |
| T3.7 | Sửa cột typo **trực tiếp trên DB**: `review_score.cotent → content`, `update_at → updated_at` (verify bằng JDBC inspect trước/sau; DB đang 0 dòng nên không mất dữ liệu); entity `ReviewScore` đã map tên đúng từ trước. **+** `existsElsewhere` thêm `AND ci.council.status <> CANCELLED` (HĐ đã hủy không chặn phân công lại) | ✅ |
| T3.8 | Secrets → env **giữ default**: `password: ${DB_PASSWORD:npg_...}`, `signerKey: "${JWT_SIGNER_KEY:DZtx...}"` (dấu nháy kép bọc ngoài để default không lẫn quote) | ✅ |
| T3.9 | Test mới: `CouncilServiceStage3Test` (16 test: deny/allow xem chéo khoa, member khoa khác, HĐ cấp Trường, deny quản lý chéo khoa + role sai, create scope, verify viewer params, cache key reflection, global admin), `GlobalExceptionHandlerTest` (1 test mapping 1049→409). **Sửa 2 test cũ**: `setUp()` Stage1/Stage2 thêm role `QUAN_TRI_VIEN_HE_THONG` cho `currentUser` + stub `lenient().findByPersonalId` → 53 test cũ không vỡ. `mvn test` = **78/78** | ✅ |

**Công cụ migration (không commit vào repo):** `Migrate.java` (Java single-file, `java -cp postgresql-42.7.11.jar Migrate.java inspect|apply <sql>`), đặt ở `%TEMP%/opencode` — có chế độ `inspect` (dumps schema + kiểm tra trùng) và `apply` (tách statement tôn trọng dollar-quoting `$$`).

**Lưu ý vận hành:**
- Lần boot app tiếp theo Hibernate (`ddl-auto: update`) sẽ thấy `version`/`content`/`updated_at` đã có → không sinh cột thừa.
- Nếu thêm env var thật thì set `DB_PASSWORD` / `JWT_SIGNER_KEY`; không set thì vẫn chạy bằng default.
- Scope chặt có thể chặn luồng frontend đang gọi HĐ khoa khác — đúng mục đích chống IDOR; nếu UI cần xem chéo thì phải cấp global role.

---

# GIAI ĐOẠN 4 — TEST & TỔNG KẾT (✅ HOÀN TẤT)

**Kết quả cuối cùng:** toàn bộ `mvn test` = **102/102 pass, BUILD SUCCESS**.

| Task | Nội dung | Trạng thái |
|------|----------|-----------|
| T4.1 | Rà soát coverage: đối chiếu toàn bộ mã lỗi council 1014–1050 với test hiện có → tìm thấy 13 nhánh chưa có test (`COUNCIL_NOT_EXISTED`, `DUPLICATE_COUNCIL_MEMBER`, `INNOVATION_ALREADY_SCORING`, `COUNCIL_MEMBER_INVALID`, `INVALID_INNOVATION_STATUS/ROUND/DEPARTMENT`, `COUNCIL_CODE_EXISTED`, `COUNCIL_INNOVATION_ALREADY_ASSIGNED`, `INNOVATION_NOT_EXISTED`, `INNOVATION_ROUND_NOT_FOUND`, `SCORE_NOT_EXISTED`) → bù bằng `CouncilServiceStage4Test` | ✅ |
| T4.2 | **Bảng case state machine đầy đủ** (`stateMatrix_updateCouncil_allFromToCombinations`): 12 cặp from×to — 5 chuyển tiếp hợp lệ, `NEW→COMPLETED` → 1040, mọi thao tác từ `COMPLETED`/`CANCELLED` → 1032; verify trạng thái không đổi khi bị chặn. Kèm `stateMatrix_deleteCouncil_softDeleteRules`: NEW/IN_PROGRESS → CANCELLED (không `delete()` vật lý), COMPLETED/CANCELLED → 1040 | ✅ |
| T4.3 | **Hợp đồng ủy quyền controller** `CouncilControllerAuthorizationContractTest` (4 test, reflection trên `@PreAuthorize` của 19 endpoint): mọi endpoint phải có `@PreAuthorize`; 10 endpoint quản lý phải giữ vai trò admin cấp (`QUAN_TRI_VIEN_HE_THONG`/`TRUONG_KHOA`/`QLKH`) và **không** cấp `TV_HOI_DONG`/`THU_KY`; 9 endpoint đọc/chấm phải có `TV_HOI_DONG`. (Test full MockMvc+JWT cần cả context bảo mật/JWT — không khả thi ở unit, nên dùng hợp đồng annotation.) | ✅ |
| T4.4 | `mvn test` full → **97/97, BUILD SUCCESS** (không lỗi mới; log MinIO `localhost:9000` là lỗi môi trường có sẵn từ `MinioMigrationRunner`, không làm fail test) | ✅ |
| T4.5 | Tổng kết ghi vào file này (mục cuối) | ✅ |
| T4.6 | **Sửa rủi ro nghiệp vụ (báo cáo sau tổng kết):** `addMembersToCouncil` (khởi tạo HĐ) giờ gọi chung `validateMemberEligibility` với `addMember` → chặn member khoa khác (1038), member thiếu vai trò HĐ (1037), trùng Chủ tịch/Thư ký (1033), COI — đồng bộ hoàn toàn. Thêm 5 test: `rejectsMemberFromOtherDepartment`, `rejectsMemberWithoutCouncilRole`, `rejectsDuplicateChairInRequest`, `createSchoolCouncil_rejectsKhoaLevelMember`, `succeedsWithEligibleMembers` | ✅ |

**Phân bổ test (102):**
| Lớp | Số test | Giai đoạn |
|------|---------|-----------|
| `CouncilServiceStage1Test` | 24 | GĐ1 |
| `CouncilServiceStage2Test` | 29 | GĐ2 |
| `CouncilServiceStage3Test` | 16 | GĐ3 |
| `CouncilServiceStage4Test` | 20 | GĐ4 (15 + 5 test T4.6) |
| `CouncilControllerAuthorizationContractTest` | 4 | GĐ4 |
| `GlobalExceptionHandlerTest` | 1 | GĐ3 |
| `InnovationServiceTest` | 3 | (sửa bug cũ, GĐ1) |
| `DocxRunSplitterTest` | 4 | (có sẵn) |
| `KltnBeApplicationTests` (contextLoads) | 1 | (có sẵn, kết nối Neon) |

---

# TỔNG KẾT TOÀN BỘ (GĐ1 → GĐ4)

## 1. Endpoint mới / thay đổi (module councils, tiền tố `/api/councils`)

| Method | Path | Quyền (controller) | Ý nghĩa |
|--------|------|---------------------|----------|
| POST | `/department` | TRUONG_KHOA, QTV_KHOA, QTV HT | Tạo HĐ cấp Khoa (service chặn creator ngoài khoa → 1050) |
| POST | `/university` | QLKH, CHU_TICH_HD_TRUONG, QTV HT | Tạo HĐ cấp Trường (service chặn role khác → 1048) |
| PUT | `/{councilId}` | 5 role quản lý | State machine + scope manage |
| POST | `/{councilId}/complete` | 5 role quản lý | Đóng HĐ khi đủ điểm |
| POST | `/{councilId}/innovations/{innovationId}/decision` | 5 role quản lý | Phê duyệt/từ chối (chỉ khi COMPLETED) |
| DELETE | `/{councilId}` | 5 role quản lý | **Soft delete → CANCELLED** |
| GET/PUT/DELETE | `/{councilId}/innovations/{iId}/scores[/{scoreId}]` | vai trò HĐ | CRUD phiếu điểm (chủ điểm / Thư ký-Chủ tịch) |

**Scope service (chống IDOR, GĐ3):** đọc = member/cùng khoa/global (HĐ Trường: mọi vai trò HĐ); ghi = TRUONG_KHOA/QTV_KHOA cùng khoa, hoặc CHU_TICH_HD_TRUONG cho HĐ Trường, hoặc global (QLKH/QTV HT).

## 2. Mã lỗi mới

- GĐ1 (1029–1043), GĐ2 (1040–1046 — chồng lấn dải, đã dùng hết tới 1046), GĐ3: **1047** `COUNCIL_ACCESS_DENIED` (403), **1048** `COUNCIL_MANAGE_DENIED` (403), **1049** `CONCURRENT_MODIFICATION` (409), **1050** `COUNCIL_DEPARTMENT_SCOPE_DENIED` (403).

## 3. Hướng dẫn vận hành (đã thực hiện / cần biết)

- **DB:** script `src/main/resources/sql/migration_council_stage3.sql` **đã chạy trên Neon** (đổi tên cột typo, thêm `councils.version`, 2 unique constraint, index). Chạy lại được (idempotent). Nếu môi trường DB khác → chạy script TRƯỚC khi boot app.
- **Env vars:** `DB_PASSWORD`, `JWT_SIGNER_KEY` (không set vẫn chạy nhờ default trong `application.yaml`).
- **Schema tham chiếu:** `council_assignment_schema.sql` đã bổ sung `review_score`, `version`, unique constraints.
- **Test:** `mvn test` (cần Redis localhost; DB Neon qua `ddl-auto: update`; log MinIO fail là có sẵn, không ảnh hưởng).

## 4. Quan sát còn lại (ngoài phạm vi, có thể làm sau)

- ~~`createDepartmentCouncil`/`createSchoolCouncil` không gọi `validateMemberEligibility` khi tạo~~ → **ĐÃ SỬA (T4.6):** `addMembersToCouncil` giờ gọi chung helper — member khoa khác/viếu sai vai trò/trùng CHU_TICH bị chặn ngay lúc tạo HĐ.
- Cache `@CacheEvict(value="councils", allEntries=true)` vẫn xóa toàn bộ — chấp nhận được với dữ liệu nhỏ.
- Test integration thật ở tầng HTTP + JWT nên đặt trong đợt riêng (cần docker compose Redis/MinIO + fixture token).

---

# TỐI ƯU PERFORMANCE (P1–P4 — ✅ HOÀN TẤT, `mvn test` 108/108)

Giải pháp tinh gọn cho data < 1.000 records (không dùng GIN trigram): hết N+1, bỏ double-verify + Redis RTT/request, gộp query login. **Lưu ý: code mẫu đề xuất ban đầu có 4 lỗi (constructor JPQL sai thứ tự/tham số, COUNT Long vs Integer, lệch ngữ nghĩa filter, thiếu countQuery) — đã sửa trước khi áp dụng.**

| Task | File | Nội dung | Trạng thái |
|------|------|----------|-----------|
| P1 | `pom.xml` | Thêm dependency `com.github.ben-manes.caffeine:caffeine` (version theo BOM Spring Boot) | ✅ |
| P2 | `CustomJwtDecoder.java` | Cache kết quả introspect 5s (`Caffeine`, max 5000 entry): mỗi request bỏ được 1 roundtrip Redis blacklist + 1 lần verify HS512 (trước: Redis + 2 verify). Init `NimbusJwtDecoder` 1 lần ở `@PostConstruct` (sửa lỗi thread-safety cũ). **Sửa điểm lỗi code mẫu:** chỉ catch `AppException/JOSEException/ParseException` → cache `false`; `RuntimeException` (Redis sập) để lan ra, KHÔNG cache. Tradeoff: token vừa logout bị chặn trễ tối đa 5s | ✅ |
| P3 | `UserRepository.java`, `AuthenticationServiceImpl.java` | Thêm `findByPersonalIdWithRolesAndPermissions` (JPQL fetch-join `roles` + `permissions`, DISTINCT — an toàn vì đều là `Set`); đổi 2 chỗ build scope: `authenticate()` + `refreshToken()`. **Giữ** `findByPersonalId` cho User/Council/Innovation → 102 test cũ không vỡ. BCrypt giữ nguyên | ✅ |
| P4 | `InnovationRoundRepository.java`, `InnovationRoundServiceImpl.java` | Thay native query bằng **JPQL projection** (phương án A): gộp đếm Phase + Criteria bằng `COUNT(DISTINCT ...)` + `CAST(... AS integer)` → hết N+1 (~30 SQL → 1 câu + 1 count). **Giữ nguyên ngữ filter cũ**: keyword ILIKE trên name/acedamicYear/description, year ILIKE một phần, enum status, `IN (ACTIVE, OPEN)` bằng FQ enum literal. `countQuery` riêng `COUNT(ir.id)` (không join → pagination đúng, không cartesian). Service nhận thẳng `Page<DTO>`, bỏ `.map(mapper)` — mapper NPE cũ khi `innovationDecision == null` cũng hết (LEFT JOIN → đếm 0) | ✅ |
| P5 | Tests | `CustomJwtDecoderTest` (3 test: cache introspect gọi 1 lần/2 request, cache invalid, RuntimeException KHÔNG được cache), `InnovationRoundRepositorySearchTest` (3 test @SpringBootTest chạy thật query trên Neon — bắt lỗi CAST/enum/GROUP BY lúc runtime). **`mvn test` = 108/108, BUILD SUCCESS** | ✅ |

**Kỳ vọng đo được:** login bỏ N+1 lúc build scope (còn ~80ms BCrypt cố định); list đợt sáng kiến: 1 SQL + 1 count thay ~30 câu; API call còn 1 verify + 0 Redis RTT (thay vì Redis + 2 verify). Nên đo trước/sau thực tế (Redis RTT phụ thuộc vị trí Redis).

**File đã sửa/thêm (đợt performance):**
- `pom.xml` (+caffeine)
- `src/main/java/fit/iuh/configuration/CustomJwtDecoder.java`
- `src/main/java/fit/iuh/repository/user/UserRepository.java`
- `src/main/java/fit/iuh/service/auth/impl/AuthenticationServiceImpl.java`
- `src/main/java/fit/iuh/repository/innovation/InnovationRoundRepository.java`
- `src/main/java/fit/iuh/service/innovation/impl/InnovationRoundServiceImpl.java`
- `src/test/java/fit/iuh/configuration/CustomJwtDecoderTest.java` (mới, 3 test)
- `src/test/java/fit/iuh/repository/innovation/InnovationRoundRepositorySearchTest.java` (mới, 3 test)

---

## FILE ĐÃ SỬA / TẠO (tính đến hết GĐ4)

**Code chính:**
- `src/main/java/fit/iuh/service/council/impl/CouncilServiceImpl.java` (trung tâm logic; GĐ3 thêm helper scope `hasAnyRole/isGlobalUser/sameDepartment/assertCanView/assertCanManage`)
- `src/main/java/fit/iuh/service/council/CouncilService.java`
- `src/main/java/fit/iuh/controller/council/CouncilController.java`
- `src/main/java/fit/iuh/exception/ErrorCode.java` (mã 1029–1050)
- `src/main/java/fit/iuh/exception/GlobalExceptionHandler.java` (GĐ3: handler optimistic lock → 1049/409)
- `src/main/java/fit/iuh/repository/council/ReviewScoreRepository.java`
- `src/main/java/fit/iuh/repository/council/CouncilInnovationRepository.java` (`existsElsewhere` loại CANCELLED)
- `src/main/java/fit/iuh/repository/council/CouncilRepository.java` (`searchCouncils` thêm 3 param scope)
- `src/main/java/fit/iuh/entity/Council.java` (GĐ3: `@Version Long version`)
- `src/main/java/fit/iuh/dto/request/council/CouncilDecisionRequest.java` (mới, GĐ2)
- `src/main/java/fit/iuh/dto/response/council/CouncilDecisionResponse.java` (mới, GĐ2)

**Cấu hình / SQL:**
- `src/main/resources/application.yaml` (GĐ3: `DB_PASSWORD`, `JWT_SIGNER_KEY` env giữ default)
- `src/main/resources/sql/council_assignment_schema.sql` (GĐ3: + `review_score`, + `version`, + unique constraints)
- `src/main/resources/sql/migration_council_stage3.sql` (mới, GĐ3 — ĐÃ CHẠY TRÊN DB NEON)

**Test:**
- `src/test/java/fit/iuh/service/CouncilServiceStage1Test.java` (24 test; GĐ3: setUp thêm admin role + lenient stub)
- `src/test/java/fit/iuh/service/CouncilServiceStage2Test.java` (29 test; GĐ3: setUp thêm admin role + lenient stub)
- `src/test/java/fit/iuh/service/CouncilServiceStage3Test.java` (mới, GĐ3, 16 test)
- `src/test/java/fit/iuh/service/CouncilServiceStage4Test.java` (mới, GĐ4, 20 test — matrix state machine + bù coverage + test T4.6)
- `src/test/java/fit/iuh/controller/CouncilControllerAuthorizationContractTest.java` (mới, GĐ4, 4 test)
- `src/test/java/fit/iuh/exception/GlobalExceptionHandlerTest.java` (mới, GĐ3, 1 test)
- `src/test/java/fit/iuh/service/InnovationServiceTest.java` (đã sửa bug có sẵn, 3 test)
