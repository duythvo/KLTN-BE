package fit.iuh.innovation.ai;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

/** Gọi KLTN-AI (mạng nội bộ, header X-Internal-Key). Lỗi ném ra để bên gọi quyết định (lưu FAILED / trả 502). */
@Component
public class AiClient {
    private final boolean enabled;
    private final RestClient http;

    public AiClient(@Value("${ai.enabled:false}") boolean enabled, @Value("${ai.base-url:http://localhost:8000}") String baseUrl,
                    @Value("${ai.internal-key:}") String key, @Value("${ai.timeout-seconds:60}") int timeoutSeconds) {
        this.enabled = enabled && !key.isBlank();
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(timeoutSeconds * 1_000);
        this.http = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).defaultHeader("X-Internal-Key", key).build();
    }

    public boolean enabled() { return enabled; }

    @SuppressWarnings("unchecked")
    public Map<String, Object> check(Map<String, Object> payload) {
        return http.post().uri("/innovations/{id}/check", payload.get("id")).body(payload).retrieve().body(Map.class);
    }

    public Map<String, Object> checkDraft(Map<String, Object> payload) {
        return http.post().uri("/innovations/{id}/check-draft", payload.get("id")).body(payload).retrieve().body(Map.class);
    }

    public void delete(String innovationId) {
        http.delete().uri("/innovations/{id}", innovationId).retrieve().toBodilessEntity();
    }

    /** AI kéo lại toàn bộ kho từ BE (chạy nền phía AI; 409 nếu đang chạy). */
    @SuppressWarnings("unchecked")
    /** force: cho xoá hàng loạt khỏi kho (lượt trước bị chặn vì định xoá quá 20% kho, người dùng đã xác nhận). */
    public Map<String, Object> syncRun(boolean force) {
        return http.post().uri(u -> u.path("/sync/run").queryParam("force", force).build()).retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> syncStatus() {
        return http.get().uri("/sync/status").retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> scanStart(String roundId) {
        return http.post().uri("/scans").body(Map.of("roundId", roundId)).retrieve().body(Map.class);
    }

    /** Lượt rà soát gần nhất của đợt; 404 nếu chưa rà soát. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> scanLatest(String roundId) {
        return http.get().uri(u -> u.path("/scans/latest").queryParam("roundId", roundId).build()).retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> usage() {
        return http.get().uri("/usage").retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> compare(String a, String b) {
        return http.get().uri(u -> u.path("/pairs/compare").queryParam("a", a).queryParam("b", b).build()).retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    /** author: người xem là tác giả của a — lời giải thích không nói nội dung của b (b chưa công bố). */
    public Map<String, Object> explain(String a, String b, boolean author) {
        return http.post().uri("/pairs/explain").body(Map.of("a", a, "b", b, "author", author)).retrieve().body(Map.class);
    }

    /** Lời giải thích đã lưu (không gọi LLM): {cached:false} khi chưa có hoặc một trong hai bài đã đổi nội dung. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> cachedExplanation(String a, String b, boolean author) {
        try {
            return http.get().uri(u -> u.path("/pairs/explanation").queryParam("a", a).queryParam("b", b).queryParam("author", author).build()).retrieve().body(Map.class);
        } catch (org.springframework.web.client.HttpClientErrorException.NotFound e) {
            // KLTN-AI bản chưa có endpoint đọc cache: coi như chưa có bản lưu → người dùng bấm "Nhờ AI giải thích"
            // (POST /pairs/explain của AI vẫn tự trả bản đã lưu nếu có, không gọi LLM)
            return Map.of("cached", false);
        }
    }

    /** doc: nội dung bản nháp (như checkDraft); other: sáng kiến trong kết quả kiểm tra nháp. 404 nếu other không thuộc kho của bản nháp. */
    @SuppressWarnings("unchecked")
    public Map<String, Object> compareDraft(Map<String, Object> doc, String other) {
        return http.post().uri("/pairs/compare-draft").body(Map.of("doc", doc, "other", other)).retrieve().body(Map.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> explainDraft(Map<String, Object> doc, String other) {
        return http.post().uri("/pairs/explain-draft").body(Map.of("doc", doc, "other", other)).retrieve().body(Map.class);
    }
}
