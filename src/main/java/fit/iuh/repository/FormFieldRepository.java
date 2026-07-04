package fit.iuh.repository;

import fit.iuh.entity.FormField;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormFieldRepository extends JpaRepository<FormField, String> {
}
