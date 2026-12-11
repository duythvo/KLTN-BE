package fit.iuh.innovation.ai;

import fit.iuh.innovation.entity.CoInnovation;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.shared.entity.User;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DuplicateCheckLabelsTest {
    static User u(String id) { return User.builder().id(id).personalId(id).build(); }

    @Test void shareAuthorByMainOrCoAuthor() {
        Innovation a = Innovation.builder().id("a").user(u("x")).build();
        Innovation b = Innovation.builder().id("b").user(u("x")).build();
        Innovation c = Innovation.builder().id("c").user(u("y")).build();
        assertTrue(DuplicateCheckService.shareAuthor(a, b));
        assertFalse(DuplicateCheckService.shareAuthor(a, c));
        c.getCoInnovation().add(CoInnovation.builder().user(u("x")).build());
        assertTrue(DuplicateCheckService.shareAuthor(a, c)); // tác giả của a là đồng tác giả của c
        assertFalse(DuplicateCheckService.shareAuthor(a, null));
    }

    @Test void hiddenOnlyWhenUnrecognizedAndNotMine() {
        Map<String, Object> c = new HashMap<>(Map.of("recognized", false, "mine", false));
        assertTrue(DuplicateCheckService.hidden(c));
        c.put("mine", true);
        assertFalse(DuplicateCheckService.hidden(c));
        c.put("mine", false); c.put("recognized", true);
        assertFalse(DuplicateCheckService.hidden(c));
    }
}
