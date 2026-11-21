package fit.iuh.evaluation.event;

import java.util.List;

/**
 * Yêu cầu gửi thông báo (phát ra sau commit) — một sự kiện dùng chung cho các thao tác ảnh hưởng người khác.
 * Module thông báo xác định người nhận theo {@code audience}; {@code type} là tên {@code Notification.Type}.
 *
 * @param audienceKey mã đơn vị (UNIT_APPROVERS), mã chi bộ (PARTY_REVIEWERS) hoặc tên vai trò (ROLE)
 * @param userIds     người nhận khi audience = USERS
 * @param dedupKey    khác null thì mỗi người nhận chỉ nhận một lần (key + ":" + userId)
 */
public record NotifyEvent(Audience audience, String audienceKey, List<String> userIds, String type,
                          String title, String content, String link, String dedupKey) {

    public enum Audience { USERS, EVALUATED_STAFF, ROLE, UNIT_APPROVERS, PARTY_REVIEWERS }

    public static NotifyEvent toUsers(List<String> userIds, String type, String title, String content, String link, String dedupKey) {
        return new NotifyEvent(Audience.USERS, null, userIds, type, title, content, link, dedupKey);
    }

    public static NotifyEvent to(Audience audience, String key, String type, String title, String content, String link, String dedupKey) {
        return new NotifyEvent(audience, key, List.of(), type, title, content, link, dedupKey);
    }
}
