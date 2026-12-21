package fit.iuh.shared.service.storage.support;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.shared.service.storage.FileStorageService;
import java.util.Base64;
import org.junit.jupiter.api.Test;

class SignatureStoreTest {

    @Test
    void dataUrlGoesToStorageAndComesBack() {
        FileStorageService storage = mock(FileStorageService.class);
        new SignatureStore(storage);
        String url =
                "data:image/png;base64,"
                        + Base64.getEncoder().encodeToString(new byte[] {1, 2, 3, 4});

        String stored = SignatureStore.toStored(url);
        assertTrue(stored.startsWith("sig:signatures/") && stored.endsWith(".png"), stored);
        assertEquals(url, SignatureStore.toDataUrl(stored));
        // cùng nội dung → cùng khoá, không tải lên lần nữa
        assertEquals(stored, SignatureStore.toStored(url));
        verify(storage, times(1))
                .store(any(java.io.InputStream.class), eq("signatures"), anyString());
        // giá trị cũ / rỗng giữ nguyên
        assertNull(SignatureStore.toStored(null));
        assertEquals(
                "data:text/plain;base64,AA==",
                SignatureStore.toDataUrl("data:text/plain;base64,AA=="));
    }

    @Test
    void storageFailureKeepsDataUrlInDb() {
        FileStorageService storage = mock(FileStorageService.class);
        when(storage.store(any(java.io.InputStream.class), anyString(), anyString()))
                .thenThrow(new RuntimeException("down"));
        new SignatureStore(storage);
        String url =
                "data:image/png;base64," + Base64.getEncoder().encodeToString(new byte[] {9, 9, 9});
        assertEquals(url, SignatureStore.toStored(url));
    }
}
