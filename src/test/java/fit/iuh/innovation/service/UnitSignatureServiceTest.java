package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.DocumentSignature;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.GeneratedDocument;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.form.DocumentSignatureRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.MarkerDocumentService;
import fit.iuh.innovation.service.form.UnitSignatureService;
import fit.iuh.innovation.service.form.impl.UnitSignatureServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationAccess;
import fit.iuh.notification.service.NotificationService;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class UnitSignatureServiceTest {
    private static final String PNG =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";
    private static final String FIELDS =
            """
            [{"name":"tac_gia","type":"signature","label":"Tác giả"},
             {"name":"xac_nhan_cua_don","type":"signature","label":"Xác nhận của đơn vị","fillStep":2,
              "signer":{"kind":"UNIT_ROLE","role":"QUAN_TRI_VIEN_KHOA","step":2}}]""";

    private final GeneratedDocumentRepository documents = mock(GeneratedDocumentRepository.class);
    private final DocumentSignatureRepository signatures = mock(DocumentSignatureRepository.class);
    private final InnovationRepository innovations = mock(InnovationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final MarkerDocumentService markerDocuments = mock(MarkerDocumentService.class);
    private final NotificationService notifications = mock(NotificationService.class);
    private final UnitSignatureService service =
            new UnitSignatureServiceImpl(
                    documents,
                    signatures,
                    innovations,
                    users,
                    markerDocuments,
                    notifications,
                    mock(InnovationAccess.class),
                    tools.jackson.databind.json.JsonMapper.builder().build());

    private final Department cntt = Department.builder().id("cntt").departmentName("CNTT").build();
    private final Department cokhi = Department.builder().id("ck").departmentName("Cơ khí").build();
    private final User head =
            User.builder()
                    .id("u-head")
                    .personalId("head")
                    .fullName("Trưởng khoa")
                    .department(cntt)
                    .roles(Set.of(Role.builder().name("QUAN_TRI_VIEN_KHOA").build()))
                    .build();

    private GeneratedDocument doc(String id, Department dept, InnovationStatus status) {
        var author =
                User.builder().id("a-" + id).fullName("Tác giả " + id).department(dept).build();
        var idea =
                Innovation.builder()
                        .id("i-" + id)
                        .innovationName("SK " + id)
                        .status(status)
                        .user(author)
                        .build();
        var template = FormTemplate.builder().id("t").name("Mẫu 2").templateType("MAU_2").build();
        var version =
                TemplateVersion.builder()
                        .id("v")
                        .formTemplate(template)
                        .fieldsV2Json(FIELDS)
                        .build();
        var d =
                GeneratedDocument.builder()
                        .id(id)
                        .formTemplate(template)
                        .templateVersion(version)
                        .innovation(idea)
                        .build();
        when(documents.findById(id)).thenReturn(Optional.of(d));
        return d;
    }

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken("head", null, List.of()));
        when(users.findByPersonalId("head")).thenReturn(Optional.of(head));
        when(signatures.findByDocumentIds(any())).thenReturn(List.of());
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void signsSeveralDocumentsWithTheProfileSignatureAndRecordsHistory() {
        head.setSignatureUrl(PNG);
        doc("d1", cntt, InnovationStatus.KHOA_APPROVED);
        doc("d2", cntt, InnovationStatus.PENDING_TRUONG_REVIEW);

        assertEquals(2, service.sign(List.of("d1", "d2"), null).signed());

        verify(markerDocuments, times(2)).refill(any(), eq(Map.of("xac_nhan_cua_don", PNG)));
        var saved = org.mockito.ArgumentCaptor.forClass(DocumentSignature.class);
        verify(signatures, times(2)).save(saved.capture());
        assertTrue(
                saved.getAllValues().stream()
                        .allMatch(
                                s ->
                                        s.getMethod() == DocumentSignature.Method.PROFILE
                                                && "xac_nhan_cua_don".equals(s.getFieldName())
                                                && "Trưởng khoa".equals(s.getSignerName())));
        verify(notifications).send(any());
    }

    @Test
    void drawnSignatureIsUsedWhenGiven() {
        doc("d1", cntt, InnovationStatus.KHOA_APPROVED);
        service.sign(List.of("d1"), PNG);
        var saved = org.mockito.ArgumentCaptor.forClass(DocumentSignature.class);
        verify(signatures).save(saved.capture());
        assertEquals(DocumentSignature.Method.DRAWN, saved.getValue().getMethod());
    }

    @Test
    void withoutAnySignatureNothingIsSigned() {
        head.setSignatureUrl(null);
        doc("d1", cntt, InnovationStatus.KHOA_APPROVED);
        assertThrows(AppException.class, () -> service.sign(List.of("d1"), null));
        verify(markerDocuments, never()).refill(any(), any());
    }

    @Test
    void onlyOwnDepartmentAndOnlyAfterFacultyApproval() {
        doc("other", cokhi, InnovationStatus.KHOA_APPROVED);
        doc("early", cntt, InnovationStatus.PENDING_KHOA_REVIEW);
        assertThrows(AppException.class, () -> service.sign(List.of("other"), PNG));
        assertThrows(AppException.class, () -> service.sign(List.of("early"), PNG));
        verify(markerDocuments, never()).refill(any(), any());
    }

    @Test
    void aDocumentIsSignedOnlyOnce() {
        var d = doc("d1", cntt, InnovationStatus.KHOA_APPROVED);
        when(signatures.findByDocumentIds(any()))
                .thenReturn(
                        List.of(
                                DocumentSignature.builder()
                                        .document(d)
                                        .fieldName("xac_nhan_cua_don")
                                        .build()));
        assertThrows(AppException.class, () -> service.sign(List.of("d1"), PNG));
    }

    @Test
    void listSplitsPendingAndSignedForTheCallersDepartment() {
        var pending = doc("p", cntt, InnovationStatus.KHOA_APPROVED);
        var signed = doc("s", cntt, InnovationStatus.TRUONG_APPROVED);
        when(documents.findForUnitSigning(eq("MAU_2"), any(), eq("cntt"), isNull()))
                .thenReturn(List.of(pending, signed));
        when(signatures.findByDocumentIds(any()))
                .thenReturn(
                        List.of(
                                DocumentSignature.builder()
                                        .document(signed)
                                        .signerName("Trưởng khoa")
                                        .signedAt(new Date())
                                        .fieldName("xac_nhan_cua_don")
                                        .build()));

        assertEquals(
                List.of("p"),
                service.list(false, null, null).stream()
                        .map(UnitSignatureService.Row::documentId)
                        .toList());
        var done = service.list(true, null, null);
        assertEquals(
                List.of("s"), done.stream().map(UnitSignatureService.Row::documentId).toList());
        assertEquals("Trưởng khoa", done.get(0).signerName());
    }
}
