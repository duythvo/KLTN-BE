package fit.iuh.innovation.client;

import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Gọi KLTN-AI (mạng nội bộ, header X-Internal-Key). Lỗi ném ra để bên gọi quyết định (lưu FAILED /
 * trả 502).
 */
@Component
public class AiClient {
    private final boolean enabled;
    private final RestClient http;

    /**
     * @param enabled bật tính năng AI (chỉ bật thật khi có {@code key})
     * @param baseUrl địa chỉ dịch vụ AI (KLTN-AI)
     * @param key khóa nội bộ gửi kèm mỗi request tới dịch vụ AI
     * @param timeoutSeconds thời gian chờ tối đa mỗi request
     */
    public AiClient(
            @Value("${ai.enabled:false}") boolean enabled,
            @Value("${ai.base-url:http://localhost:8000}") String baseUrl,
            @Value("${ai.internal-key:}") String key,
            @Value("${ai.timeout-seconds:60}") int timeoutSeconds) {
        this.enabled = enabled && !key.isBlank();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(timeoutSeconds * 1_000);
        this.http =
                RestClient.builder()
                        .baseUrl(baseUrl)
                        .requestFactory(factory)
                        .defaultHeader("X-Internal-Key", key)
                        .build();
    }

    /** AI đang bật (cấu hình bật và có khóa nội bộ). */
    public boolean enabled() {
        return enabled;
    }

    /** Gửi một sáng kiến cho AI kiểm tra trùng; trả về kết quả của AI. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> check(Map<String, Object> payload) {
        return http.post()
                .uri("/innovations/{id}/check", payload.get("id"))
                .body(payload)
                .retrieve()
                .body(Map.class);
    }

    /** Kiểm tra trùng cho bản nháp (không đưa vào kho đối chiếu). */
    public Map<String, Object> checkDraft(Map<String, Object> payload) {
        return http.post()
                .uri("/innovations/{id}/check-draft", payload.get("id"))
                .body(payload)
                .retrieve()
                .body(Map.class);
    }

    /** Xóa sáng kiến khỏi kho đối chiếu của AI. */
    public void delete(String innovationId) {
        http.delete().uri("/innovations/{id}", innovationId).retrieve().toBodilessEntity();
    }

    /**
     * AI kéo lại toàn bộ kho từ BE (chạy nền phía AI; 409 nếu đang chạy). {@code force}: cho xoá
     * hàng loạt khỏi kho (lượt trước bị chặn vì định xoá quá 20% kho, người dùng đã xác nhận).
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> syncRun(boolean force) {
        return http.post()
                .uri(u -> u.path("/sync/run").queryParam("force", force).build())
                .retrieve()
                .body(Map.class);
    }

    /** Trạng thái lượt đồng bộ kho gần nhất. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> syncStatus() {
        return http.get().uri("/sync/status").retrieve().body(Map.class);
    }

    /** Mức dùng AI (chi phí theo tháng, ngân sách). */
    @SuppressWarnings("unchecked")
    public Map<String, Object> usage() {
        return http.get().uri("/usage").retrieve().body(Map.class);
    }

    /** So sánh chi tiết hai sáng kiến (các đoạn trùng theo từng phần). */
    @SuppressWarnings("unchecked")
    public Map<String, Object> compare(String a, String b) {
        return http.get()
                .uri(u -> u.path("/pairs/compare").queryParam("a", a).queryParam("b", b).build())
                .retrieve()
                .body(Map.class);
    }

    /**
     * doc: nội dung bản nháp (như checkDraft); other: sáng kiến trong kết quả kiểm tra nháp. 404
     * nếu other không thuộc kho của bản nháp.
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> compareDraft(Map<String, Object> doc, String other) {
        return http.post()
                .uri("/pairs/compare-draft")
                .body(Map.of("doc", doc, "other", other))
                .retrieve()
                .body(Map.class);
    }
}
