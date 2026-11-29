package fit.iuh.evaluation.template.sign;

import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class SignFlowServiceTest {
    final SignRequestRepository requests = mock(SignRequestRepository.class);
    final TemplateVersionRepository versions = mock(TemplateVersionRepository.class);
    final TemplateSourceResolver resolver = mock(TemplateSourceResolver.class);
    final EvaluationAccessPolicy access = mock(EvaluationAccessPolicy.class);
    final UserRepository users = mock(UserRepository.class);
    final DepartmentRepository departments = mock(DepartmentRepository.class);
    final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    final SignFlowService service = new SignFlowServiceImpl(requests, versions, resolver, mock(MarkerDocumentService.class), new MarkerValueValidator(),
            access, users, departments, mock(EmulationDossierRepository.class), mock(PartyCellRepository.class), events);

    final Department dept = Department.builder().id("d1").departmentName("Khoa CNTT").headUserId("head").build();
    final User staff = User.builder().id("staff").fullName("Nhân viên").department(dept).signatureUrl("data:image/png;base64,AA==").build();
    final User head = User.builder().id("head").fullName("Trưởng khoa").department(dept).signatureUrl("data:image/png;base64,BB==").build();
    final User rector = User.builder().id("rector").fullName("Hiệu trưởng").signatureUrl("data:image/png;base64,CC==")
            .roles(Set.of(Role.builder().name("CHU_TICH_HD_TRUONG").build())).build();
    final User tchc = User.builder().id("tchc").fullName("TC-HC").signatureUrl("data:image/png;base64,DD==").build();
    final TemplateVersion version = TemplateVersion.builder().id("v1")
            .formTemplate(FormTemplate.builder().id("t1").name("Phiếu").templateType("EES:MAU_01").build()).build();

    static MarkerFieldSchema signature(String name, String kind, String role, int step) {
        return new MarkerFieldSchema(name, name, "signature", null, null, null, null, null, null, null, 1.0, null, null, null, null, null, null,
                null, null, null, new MarkerFieldSchema.Signer(kind, role, step));
    }

    @BeforeEach void setUp() {
        for (var u : List.of(staff, head, rector, tchc)) when(users.findById(u.getId())).thenReturn(Optional.of(u));
        when(departments.findById("d1")).thenReturn(Optional.of(dept));
        when(users.findByRoles_Name("CHU_TICH_HD_TRUONG")).thenReturn(List.of(rector));
        when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc("t1")).thenReturn(Optional.of(version));
        when(versions.findById("v1")).thenReturn(Optional.of(version));
        var name = new MarkerFieldSchema("ho_ten", "Họ tên", "text", true, null, null, null, null, null, null, 1.0);
        when(resolver.fields(version)).thenReturn(List.of(name, signature("ky_nv", "CREATOR", null, 1),
                signature("ky_tk", "UNIT_ROLE", "QUAN_TRI_VIEN_KHOA", 2), signature("ky_ht", "SCHOOL_ROLE", "CHU_TICH_HD_TRUONG", 2)));
        when(resolver.resolve(eq(version), anyMap(), any())).thenAnswer(i -> new TemplateSourceResolver.Resolved(
                new LinkedHashMap<>(i.<Map<String, Object>>getArgument(1)), new SourceContext(null, null, "d1", null), List.of(), List.of()));
        when(requests.saveAndFlush(any())).thenAnswer(i -> { SignRequest r = i.getArgument(0); r.setId("r1");
            r.getSteps().forEach(s -> s.setId(s.getFieldName())); return r; });
        when(requests.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    SignRequest saved;

    private SignFlowService.RequestView as(User u, java.util.function.Supplier<SignFlowService.RequestView> action) {
        when(access.currentUser()).thenReturn(u);
        var view = action.get();
        if (saved != null) when(requests.findById("r1")).thenReturn(Optional.of(saved));
        return view;
    }

    private Map<String, String> statuses(SignFlowService.RequestView v) {
        Map<String, String> out = new TreeMap<>();
        v.steps().forEach(s -> out.put(s.fieldName(), s.status()));
        return out;
    }

    @Test void stepsGoInOrderAndTheSameStepIsSignedInParallel() {
        var created = as(staff, () -> service.create(new SignFlowService.CreateRequest("t1", "Phiếu của tôi", Map.of("ho_ten", "A"), null, null)));
        saved = captureSaved();
        when(requests.findById("r1")).thenReturn(Optional.of(saved));
        assertEquals(Map.of("ky_ht", "WAITING", "ky_nv", "PENDING", "ky_tk", "WAITING"), statuses(created));
        assertEquals("ky_nv", created.myPendingStepId());
        assertEquals("head", created.steps().stream().filter(s -> s.fieldName().equals("ky_tk")).findFirst().orElseThrow().assigneeId(),
                "trưởng đơn vị đã gán ký thay vai trò Trưởng khoa");

        // chưa tới lượt / không giao cho mình
        when(access.currentUser()).thenReturn(head);
        assertThrows(AppException.class, () -> service.sign("r1", "ky_tk"));
        assertThrows(AppException.class, () -> service.sign("r1", "ky_nv"));

        var afterFirst = as(staff, () -> service.sign("r1", "ky_nv"));
        assertEquals(Map.of("ky_ht", "PENDING", "ky_nv", "SIGNED", "ky_tk", "PENDING"), statuses(afterFirst));
        assertEquals(2, afterFirst.currentStep());
        var afterHead = as(head, () -> service.sign("r1", "ky_tk"));
        assertEquals("SIGNING", afterHead.status());
        var done = as(rector, () -> service.sign("r1", "ky_ht"));
        assertEquals("COMPLETED", done.status());
        assertEquals("Hiệu trưởng", done.steps().stream().filter(s -> s.fieldName().equals("ky_ht")).findFirst().orElseThrow().signerName());
        verify(events, atLeast(3)).publishEvent(any(fit.iuh.evaluation.event.NotifyEvent.class));
    }

    @Test void aSignerCanGiveItBackWithAReasonAndItStopsThere() {
        as(staff, () -> service.create(new SignFlowService.CreateRequest("t1", "Phiếu", Map.of("ho_ten", "A"), null, null)));
        saved = captureSaved();
        when(requests.findById("r1")).thenReturn(Optional.of(saved));
        when(access.currentUser()).thenReturn(staff);
        assertThrows(AppException.class, () -> service.giveBack("r1", "ky_nv", " "));
        var back = service.giveBack("r1", "ky_nv", "Sai họ tên");
        assertEquals("RETURNED", back.status());
        assertEquals("Sai họ tên", back.returnReason());
        assertThrows(AppException.class, () -> service.sign("r1", "ky_nv"));
    }

    @Test void requiredContentAndAKnownSignerAreNeededToSend() {
        when(access.currentUser()).thenReturn(staff);
        assertThrows(RuntimeException.class, () -> service.create(new SignFlowService.CreateRequest("t1", "Phiếu", Map.of(), null, null)));
        when(users.findByRoles_Name("CHU_TICH_HD_TRUONG")).thenReturn(List.of());
        assertThrows(AppException.class, () -> service.create(new SignFlowService.CreateRequest("t1", "Phiếu", Map.of("ho_ten", "A"), null, null)));
    }

    @Test void aLaterSignerFillsTheirScoreColumnBeforeSigningAndTotalsAreRecomputed() throws Exception {
        var unit = new MarkerFieldSchema("dv", "Điểm đơn vị", "number", true, null, null, null, null, null, null, 1.0, null, null, null, null, null, null, 0.0, 20.0, "score", null);
        var school = new MarkerFieldSchema("bgh", "Điểm BGH", "number", true, null, null, null, null, null, null, 1.0, null, null, null, null, null, null, 0.0, 20.0, "score", null, null, 2);
        var total = new MarkerFieldSchema("tong", "Tổng", "number", null, null, null, null, null, null, null, 1.0, null, null, null, null, null, null, null, null, null, null,
                new MarkerFieldSchema.Compute("sum", List.of("dv", "bgh")), null);
        when(resolver.fields(version)).thenReturn(List.of(unit, school, total, signature("ky_nv", "CREATOR", null, 1), signature("ky_tk", "UNIT_ROLE", "QUAN_TRI_VIEN_KHOA", 2)));
        // người lập không điền (và không gửi được) cột của bước 2; ô tổng do server tính
        as(staff, () -> service.create(new SignFlowService.CreateRequest("t1", "Phiếu chấm", Map.of("dv", "18", "bgh", "20", "tong", "999"), null, null)));
        saved = captureSaved();
        when(requests.findById("r1")).thenReturn(Optional.of(saved));
        assertFalse(saved.getValuesJson().contains("\"bgh\""), saved.getValuesJson());
        assertTrue(saved.getValuesJson().contains("\"tong\":\"18\""), saved.getValuesJson());
        as(staff, () -> service.sign("r1", "ky_nv"));

        var atStep2 = as(head, () -> service.get("r1"));
        assertEquals(List.of("bgh"), atStep2.myFields().stream().map(MarkerFieldSchema::name).toList());
        when(access.currentUser()).thenReturn(head);
        assertThrows(RuntimeException.class, () -> service.sign("r1", "ky_tk", Map.of()), "cột BGH bắt buộc");
        assertThrows(RuntimeException.class, () -> service.sign("r1", "ky_tk", Map.of("bgh", "25")), "vượt điểm tối đa");
        var done = service.sign("r1", "ky_tk", Map.of("bgh", "19"));
        assertEquals("COMPLETED", done.status());
        assertTrue(saved.getValuesJson().contains("\"tong\":\"37\""), saved.getValuesJson());
    }

    private SignRequest captureSaved() {
        var captor = org.mockito.ArgumentCaptor.forClass(SignRequest.class);
        verify(requests, atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }
}
