package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.*;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/**
 * Durable links require both a valid attachment signature and the application's authenticated
 * session.
 */
public interface FormAttachmentService {
    public record OpenedFile(Resource resource, String name, MediaType mediaType) {}

    Map<String, String> upload(MultipartFile file);

    OpenedFile open(String token);

    Map<String, Object> resolve(List<MarkerFieldSchema> fields, Map<String, Object> input);

    List<Map<String, String>> collect(Object values);
}
