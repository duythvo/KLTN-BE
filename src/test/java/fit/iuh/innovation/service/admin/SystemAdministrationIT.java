package fit.iuh.innovation.service.admin;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.repository.user.*;
import fit.iuh.shared.runner.*;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("admin-it")
@EnabledIfSystemProperty(named = "kltn.admin.tests", matches = "true")
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SystemAdministrationIT {
    @MockitoBean AdminUserInitializer initializer;
    @MockitoBean DatabaseConstraintMigrator migrator;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired ObjectMapper json;

    @org.springframework.beans.factory.annotation.Value("${local.server.port}")
    int port;

    final HttpClient client = HttpClient.newHttpClient();
    static String adminToken, lecturerToken, accountId, backupId;
    static String adminLogin = "admin-it-" + UUID.randomUUID();
    static String lecturerLogin = "lecturer-it-" + UUID.randomUUID();
    static String accountLogin = "provisioned-it-" + UUID.randomUUID();
    static final String PASSWORD = "Valid@12345";

    @BeforeAll
    static void storageFixture() throws Exception {
        Files.createDirectories(Path.of("target/admin-it-storage/templates"));
        Files.writeString(
                Path.of("target/admin-it-storage/templates/proof.txt"),
                "KLTN storage backup proof");
    }

    HttpResponse<byte[]> call(String method, String path, String token, Object body)
            throws Exception {
        var request =
                HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        request.method(
                method,
                body == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        return client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    JsonNode body(HttpResponse<byte[]> response) {
        return json.readTree(response.body());
    }

    String login(String name, String password) throws Exception {
        var response =
                call("POST", "/auth/token", null, Map.of("personalId", name, "password", password));
        assertEquals(200, response.statusCode(), new String(response.body()));
        return body(response).path("result").path("token").asString();
    }

    void status(int expected, HttpResponse<byte[]> response) {
        assertEquals(expected, response.statusCode(), new String(response.body()));
    }

    @Test
    @Order(1)
    void seedAndAuthorize() throws Exception {
        var admin = roles.save(Role.builder().name("ADMIN").description("Admin IT").build());
        var lecturer =
                roles.save(Role.builder().name("GIANG_VIEN").description("Lecturer IT").build());
        roles.save(Role.builder().name("USER").description("Default").build());
        users.save(
                User.builder()
                        .personalId(adminLogin)
                        .fullName("Integration Admin")
                        .password(encoder.encode(PASSWORD))
                        .roles(Set.of(admin))
                        .build());
        users.save(
                User.builder()
                        .personalId(lecturerLogin)
                        .fullName("Integration Lecturer")
                        .password(encoder.encode(PASSWORD))
                        .roles(Set.of(lecturer))
                        .build());
        adminToken = login(adminLogin, PASSWORD);
        lecturerToken = login(lecturerLogin, PASSWORD);
        status(
                401,
                call(
                        "POST",
                        "/users",
                        null,
                        Map.of(
                                "personalId",
                                "anonymous",
                                "password",
                                PASSWORD,
                                "fullName",
                                "Anonymous")));
        status(
                403,
                call(
                        "POST",
                        "/users",
                        lecturerToken,
                        Map.of(
                                "personalId",
                                "forbidden",
                                "password",
                                PASSWORD,
                                "fullName",
                                "Forbidden")));
        for (String path :
                List.of("/admin/backups", "/admin/audit", "/users", "/roles", "/permissions")) {
            status(403, call("GET", path, lecturerToken, null));
        }
        status(200, call("GET", "/users", adminToken, null));
    }

    @Test
    @Order(2)
    void provisionValidateAndPreventEscalation() throws Exception {
        var response =
                call(
                        "POST",
                        "/users",
                        adminToken,
                        Map.of(
                                "personalId",
                                accountLogin,
                                "password",
                                PASSWORD,
                                "fullName",
                                "Provisioned account",
                                "email",
                                accountLogin + "@example.invalid",
                                "roles",
                                List.of("GIANG_VIEN")));
        status(200, response);
        accountId = body(response).path("result").path("id").asString();
        assertTrue(body(response).path("result").path("isActive").asBoolean());
        var token = login(accountLogin, PASSWORD);
        status(200, call("PUT", "/users/" + accountId, token, Map.of("phoneNumber", "0900000001")));
        assertEquals(
                "Provisioned account",
                users.findByPersonalId(accountLogin).orElseThrow().getFullName());
        var adminId = users.findByPersonalId(adminLogin).orElseThrow().getId();
        status(
                403,
                call(
                        "PUT",
                        "/users/" + adminId,
                        token,
                        Map.of("fullName", "Unauthorized overwrite")));
        assertEquals(
                "Integration Admin",
                users.findByPersonalId(adminLogin).orElseThrow().getFullName());
        status(
                403,
                call("PUT", "/admin/users/" + adminId + "/status", token, Map.of("active", false)));
        status(
                403,
                call(
                        "PUT",
                        "/admin/users/" + adminId + "/password",
                        token,
                        Map.of("password", "Changed@12345")));
        status(403, call("PUT", "/users/" + accountId, token, Map.of("roles", List.of("ADMIN"))));
        assertEquals(
                "GIANG_VIEN",
                users.findByPersonalId(accountLogin)
                        .orElseThrow()
                        .getRoles()
                        .iterator()
                        .next()
                        .getName());
        status(
                400,
                call(
                        "PUT",
                        "/users/" + accountId,
                        adminToken,
                        Map.of("roles", List.of("UNKNOWN"))));
        status(
                400,
                call(
                        "POST",
                        "/users",
                        adminToken,
                        Map.of(
                                "personalId",
                                accountLogin,
                                "password",
                                PASSWORD,
                                "fullName",
                                "Duplicate")));
        status(
                400,
                call(
                        "POST",
                        "/users",
                        adminToken,
                        Map.of(
                                "personalId",
                                "weak-password",
                                "password",
                                "123",
                                "fullName",
                                "Invalid")));
        status(
                400,
                call(
                        "PUT",
                        "/admin/users/" + accountId + "/password",
                        adminToken,
                        Map.of("password", "weak")));
        var self = users.findByPersonalId(adminLogin).orElseThrow();
        status(
                409,
                call(
                        "PUT",
                        "/admin/users/" + self.getId() + "/status",
                        adminToken,
                        Map.of("active", false)));
        status(
                409,
                call(
                        "PUT",
                        "/users/" + self.getId(),
                        adminToken,
                        Map.of("roles", List.of("USER"))));
    }

    @Test
    @Order(3)
    void revokeTokensOnLockUnlockResetAndRoleChanges() throws Exception {
        String token = login(accountLogin, PASSWORD);
        status(
                200,
                call(
                        "PUT",
                        "/admin/users/" + accountId + "/status",
                        adminToken,
                        Map.of("active", false)));
        status(401, call("GET", "/users/my-info", token, null));
        status(
                401,
                call(
                        "POST",
                        "/auth/token",
                        null,
                        Map.of("personalId", accountLogin, "password", PASSWORD)));
        status(
                200,
                call(
                        "PUT",
                        "/admin/users/" + accountId + "/status",
                        adminToken,
                        Map.of("active", true)));
        status(401, call("GET", "/users/my-info", token, null));
        token = login(accountLogin, PASSWORD);
        status(
                200,
                call(
                        "PUT",
                        "/admin/users/" + accountId + "/password",
                        adminToken,
                        Map.of("password", "Changed@12345")));
        status(401, call("GET", "/users/my-info", token, null));
        status(401, call("POST", "/auth/refresh", null, Map.of("token", token)));
        status(
                401,
                call(
                        "POST",
                        "/auth/token",
                        null,
                        Map.of("personalId", accountLogin, "password", PASSWORD)));
        token = login(accountLogin, "Changed@12345");
        status(
                200,
                call("PUT", "/users/" + accountId, adminToken, Map.of("roles", List.of("USER"))));
        status(401, call("GET", "/users/my-info", token, null));
        status(200, call("GET", "/users/my-info", login(accountLogin, "Changed@12345"), null));
    }

    @Test
    @Order(4)
    void fullBackupDownloadsRealDataAndRestoresToSeparateDatabase() throws Exception {
        var response =
                call(
                        "POST",
                        "/admin/backups",
                        adminToken,
                        Map.of("type", "FULL", "description", "Integration restore proof"));
        status(202, response);
        backupId = body(response).path("result").path("id").asString();
        JsonNode job = null;
        for (int attempt = 0; attempt < 100; attempt++) {
            var list =
                    body(call("GET", "/admin/backups", adminToken, null))
                            .path("result")
                            .path("content");
            for (var item : list) if (item.path("id").asString().equals(backupId)) job = item;
            if (job != null && !job.path("status").asString().equals("IN_PROGRESS")) break;
            Thread.sleep(200);
        }
        assertNotNull(job);
        assertEquals("COMPLETED", job.path("status").asString(), job.toString());
        var archive = call("GET", "/admin/backups/" + backupId + "/download", adminToken, null);
        status(200, archive);
        assertEquals(
                job.path("sha256").asString(),
                HexFormat.of()
                        .formatHex(
                                java.security.MessageDigest.getInstance("SHA-256")
                                        .digest(archive.body())));
        boolean storageFound = false, dumpFound = false;
        try (var zip = new ZipInputStream(new java.io.ByteArrayInputStream(archive.body()))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (entry.getName().equals("database.dump")) {
                    Files.copy(
                            zip,
                            Path.of("target/admin-it-proof.dump"),
                            StandardCopyOption.REPLACE_EXISTING);
                    dumpFound = true;
                }
                if (entry.getName().equals("storage/templates/proof.txt")) {
                    assertEquals("KLTN storage backup proof", new String(zip.readAllBytes()));
                    storageFound = true;
                }
            }
        }
        assertTrue(dumpFound);
        assertTrue(storageFound);
        run(
                "docker",
                "cp",
                "target/admin-it-proof.dump",
                "kltn-admin-test-db:/tmp/admin-it-proof.dump");
        run(
                "docker",
                "exec",
                "kltn-admin-test-db",
                "dropdb",
                "-U",
                "postgres",
                "--if-exists",
                "kltn_admin_restored");
        run(
                "docker",
                "exec",
                "kltn-admin-test-db",
                "createdb",
                "-U",
                "postgres",
                "kltn_admin_restored");
        run(
                "docker",
                "exec",
                "kltn-admin-test-db",
                "pg_restore",
                "-U",
                "postgres",
                "--no-owner",
                "--no-acl",
                "--exit-on-error",
                "-d",
                "kltn_admin_restored",
                "/tmp/admin-it-proof.dump");
        String restored =
                run(
                        "docker",
                        "exec",
                        "kltn-admin-test-db",
                        "psql",
                        "-U",
                        "postgres",
                        "-d",
                        "kltn_admin_restored",
                        "-tAc",
                        "select personal_id from users where personal_id='" + accountLogin + "'");
        assertEquals(accountLogin, restored.trim());
        status(403, call("GET", "/admin/backups/" + backupId + "/download", lecturerToken, null));
        status(200, call("DELETE", "/admin/backups/" + backupId, adminToken, null));
        status(404, call("GET", "/admin/backups/" + backupId + "/download", adminToken, null));
        var audit =
                body(call("GET", "/admin/audit?size=100", adminToken, null))
                        .path("result")
                        .path("content")
                        .toString();
        assertTrue(audit.contains("BACKUP_COMPLETED"));
        assertTrue(audit.contains("PASSWORD_RESET"));
        assertFalse(audit.contains("Changed@12345"));
    }

    String run(String... command) throws Exception {
        var process = new ProcessBuilder(command).redirectErrorStream(true).start();
        String output = new String(process.getInputStream().readAllBytes());
        assertEquals(0, process.waitFor(), output);
        return output;
    }
}
