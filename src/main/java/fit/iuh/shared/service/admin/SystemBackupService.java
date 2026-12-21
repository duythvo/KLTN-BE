package fit.iuh.shared.service.admin;

import fit.iuh.innovation.entity.SystemBackup;
import fit.iuh.shared.exception.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import org.springframework.data.domain.*;

/**
 * Sao lưu hệ thống: tạo, chạy, liệt kê, tải về, xóa bản sao lưu; khôi phục các job bị gián đoạn khi
 * khởi động.
 */
public interface SystemBackupService {
    void recoverInterruptedJobs();

    Page<SystemBackup> list(
            int page, int size, SystemBackup.Type type, SystemBackup.Status status, String keyword);

    SystemBackup create(SystemBackup.Type type, String description);

    void execute(SystemBackup job);

    Path download(String id);

    void delete(String id);
}
