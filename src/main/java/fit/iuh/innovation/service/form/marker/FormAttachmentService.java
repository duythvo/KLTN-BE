package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

/** Durable links require both a valid attachment signature and the application's authenticated session. */
public interface FormAttachmentService {
    public record OpenedFile(Resource resource, String name, MediaType mediaType) {}

    Map<String, String> upload(MultipartFile file);
    OpenedFile open(String token);
    Map<String, Object> resolve(List<MarkerFieldSchema> fields, Map<String, Object> input);
    List<Map<String, String>> collect(Object values);
}
