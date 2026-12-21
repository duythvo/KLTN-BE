package fit.iuh.innovation.service.innovation;

import java.time.LocalDate;
import java.util.*;

/**
 * Lịch của các đợt đang hoạt động nhìn từ người đăng nhập (trang chủ, mục 10): giai đoạn Nộp / Chấm
 * cấp Khoa lấy theo lịch riêng của khoa người dùng nếu khoa đã đặt.
 */
public interface MyScheduleService {

    /**
     * Một giai đoạn trên lịch: {@code faculty} = lấy theo lịch riêng của khoa; {@code current} /
     * {@code done} so với hôm nay.
     */
    record Phase(
            String name,
            String type,
            String level,
            LocalDate start,
            LocalDate end,
            boolean deadline,
            boolean current,
            boolean done,
            boolean faculty) {}

    /** Hạn gần nhất sắp tới và số ngày còn lại. */
    record Deadline(String label, LocalDate date, long daysLeft) {}

    /** Lịch của một đợt đang hoạt động nhìn từ người dùng. */
    record RoundSchedule(
            String roundId,
            String roundName,
            String departmentName,
            boolean facultySchedule,
            LocalDate today,
            List<Phase> phases,
            Deadline nextDeadline,
            boolean submissionOpen) {}

    /** Lịch các đợt đang hoạt động của người đang đăng nhập. */
    List<RoundSchedule> mine();
}
