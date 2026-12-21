package fit.iuh.innovation.service.ai.impl;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.client.AiClient;
import fit.iuh.innovation.event.AiEvents;
import fit.iuh.innovation.repository.ai.DuplicateCheckRepository;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

class DuplicateCheckDrainTest {
    @Test
    void runsDueInSubmitOrderAndSkipsJustEdited() throws Exception {
        AiClient ai = mock(AiClient.class);
        when(ai.enabled()).thenReturn(true);
        var checks = mock(DuplicateCheckRepository.class);
        var service =
                spy(
                        new DuplicateCheckServiceImpl(
                                ai,
                                checks,
                                null,
                                null,
                                null,
                                null,
                                mock(TransactionTemplate.class),
                                null,
                                null));
        for (String id : List.of("a", "b", "c")) service.request(id);
        service.onChanged(new AiEvents.InnovationChanged("moi")); // chưa đủ 10 giây
        Thread.sleep(20);
        when(checks.idsInSubmitOrder(any())).thenReturn(List.of("c", "a", "b"));
        // "b" bị sửa tiếp trong lúc "c" đang chạy → để lại cho lượt sau
        doAnswer(
                        x -> {
                            service.onChanged(new AiEvents.InnovationChanged("b"));
                            return null;
                        })
                .when(service)
                .run("c");

        service.drain();

        verify(checks)
                .idsInSubmitOrder(argThat(ids -> Set.copyOf(ids).equals(Set.of("a", "b", "c"))));
        var order = inOrder(service);
        order.verify(service).run("c");
        order.verify(service).run("a");
        verify(service, never()).run("b");
        verify(service, never()).run("moi");
    }
}
