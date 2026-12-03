package co.edu.univalle.fleetops.document.service.domain.model;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class CorrectionFieldTest {

	@Test
	void should_create_an_absent_field() {
		CorrectionField<String> field = CorrectionField.absent();

		assertThat(field.present()).isFalse();
		assertThat(field.value()).isNull();
	}

	@Test
	void should_create_a_present_field_with_value() {
		CorrectionField<String> field = CorrectionField.of("SOAT-12345");

		assertThat(field.present()).isTrue();
		assertThat(field.value()).isEqualTo("SOAT-12345");
	}

	@Test
	void should_create_a_present_field_with_null_value() {
		CorrectionField<String> field = CorrectionField.of(null);

		assertThat(field.present()).isTrue();
		assertThat(field.value()).isNull();
	}

	@Test
	void should_reject_an_absent_field_with_value() {
		assertThatIllegalArgumentException()
				.isThrownBy(() -> new CorrectionField<>(false, "SOAT-12345"))
				.withMessage("Un campo ausente no puede contener un valor");
	}

	@Test
	void should_preserve_original_value_when_field_is_absent() {
		CorrectionField<String> field = CorrectionField.absent();

		assertThat(field.resolve("SOAT-12345"))
				.isEqualTo("SOAT-12345");
	}

	@Test
	void should_resolve_new_value_when_field_is_present() {
		CorrectionField<String> field = CorrectionField.of("SOAT-67890");

		assertThat(field.resolve("SOAT-12345"))
				.isEqualTo("SOAT-67890");
	}

	@Test
	void should_resolve_null_when_field_is_explicitly_null() {
		CorrectionField<String> field = CorrectionField.of(null);

		assertThat(field.resolve("SOAT-12345")).isNull();
	}

	@Test
	void should_resolve_a_date_field() {
		LocalDate original = LocalDate.of(2026, 11, 28);
		LocalDate corrected = LocalDate.of(2027, 11, 28);

		CorrectionField<LocalDate> field = CorrectionField.of(corrected);

		assertThat(field.resolve(original)).isEqualTo(corrected);
	}

	@Test
	void should_preserve_null_when_original_value_is_null_and_field_is_absent() {
		CorrectionField<LocalDate> field = CorrectionField.absent();

		assertThat(field.resolve(null)).isNull();
	}

}
