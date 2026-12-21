package fit.iuh.notification.service.impl;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.iuh.notification.entity.Notification;
import fit.iuh.notification.repository.NotificationRepository;
import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
@DisplayName("Thông báo trong ứng dụng (NotificationService)")
class NotificationServiceTest {
    @Mock NotificationRepository repo;
    @Mock UserRepository users;
    @InjectMocks NotificationServiceImpl service;

    private static NotificationService.Message msg(String user, String key) {
        return new NotificationService.Message(
                user, "T", "C", Notification.Type.RESCORE_REQUESTED, "/x", key);
    }

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("gv1", "x"));
        lenient()
                .when(users.findByPersonalId("gv1"))
                .thenReturn(Optional.of(User.builder().id("u1").personalId("gv1").build()));
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("TC-N1: dedupKey đã gửi hoặc trùng trong cùng lô thì bỏ qua")
    void skipsDuplicates() {
        when(repo.findByDedupKeyIn(any()))
                .thenReturn(List.of(Notification.builder().dedupKey("K1").build()));
        int sent =
                service.send(
                        List.of(
                                msg("u1", "K1"),
                                msg("u2", "K2"),
                                msg("u3", "K2"),
                                msg("u4", null)));
        assertEquals(2, sent); // K2 (một lần) + thông báo không có key
        verify(repo).saveAll(argThat(list -> ((List<?>) list).size() == 2));
    }

    @Test
    @DisplayName("Hai tiến trình cùng gửi (vi phạm unique) → không ném lỗi, trả 0")
    void raceOnUniqueKeyIsSwallowed() {
        when(repo.findByDedupKeyIn(any())).thenReturn(List.of());
        when(repo.saveAll(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertEquals(0, service.send(List.of(msg("u1", "K1"))));
    }

    @Test
    @DisplayName("Danh sách rỗng hoặc thiếu người nhận → không ghi gì")
    void nothingToSend() {
        assertEquals(0, service.send(List.of()));
        assertEquals(0, service.send(List.of(msg(null, null))));
        verify(repo, never()).saveAll(any());
    }

    @Test
    @DisplayName("Chỉ chủ thông báo mới đánh dấu đã đọc được")
    void markReadOwnerOnly() {
        when(repo.findById("n-other"))
                .thenReturn(
                        Optional.of(
                                Notification.builder().id("n-other").userId("someone").build()));
        assertThrows(AppException.class, () -> service.markRead("n-other"));

        Notification mine =
                Notification.builder().id("n1").userId("u1").createdAt(Instant.now()).build();
        when(repo.findById("n1")).thenReturn(Optional.of(mine));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        assertTrue(service.markRead("n1").read());
        assertNotNull(mine.getReadAt());
    }

    @Test
    @DisplayName("Đếm chưa đọc và đánh dấu tất cả theo người đang đăng nhập")
    void unreadAndMarkAll() {
        when(repo.countByUserIdAndReadFalse("u1")).thenReturn(4L);
        when(repo.markAllRead(eq("u1"), any())).thenReturn(4);
        assertEquals(4L, service.unreadCount());
        assertEquals(4, service.markAllRead());
    }
}
