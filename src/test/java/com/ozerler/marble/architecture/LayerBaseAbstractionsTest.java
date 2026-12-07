package com.ozerler.marble.architecture;

import java.math.BigDecimal;
import java.util.Optional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.criteria.CriteriaBuilder;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.support.JpaEntityInformation;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import com.ozerler.marble.controller.AbstractController;
import com.ozerler.marble.repository.AbstractCustomRepository;
import com.ozerler.marble.repository.BaseRepositoryImpl;
import com.ozerler.marble.service.AbstractService;

class LayerBaseAbstractionsTest {

    @Test
    @DisplayName("AbstractController provides shared flash, activeNav, and redirect helpers")
    void abstractControllerHelpersWork() {
        TestController controller = new TestController();
        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        ExtendedModelMap model = new ExtendedModelMap();

        controller.flashSuccess(redirect, "Kaydedildi");
        controller.flashError(redirect, "Hata");
        controller.nav(model, "blocks");

        Assertions.assertThat(redirect.getFlashAttributes().get("successMessage")).isEqualTo("Kaydedildi");
        Assertions.assertThat(redirect.getFlashAttributes().get("errorMessage")).isEqualTo("Hata");
        Assertions.assertThat(model.getAttribute("activeNav")).isEqualTo("blocks");
        Assertions.assertThat(controller.go("/blocks")).isEqualTo("redirect:/blocks");
        Assertions.assertThat(controller.go("redirect:/blocks")).isEqualTo("redirect:/blocks");
        Assertions.assertThat(controller.go("   ")).isEqualTo("redirect:/");
    }

    @Test
    @DisplayName("AbstractService provides shared lookup, text, money, and bounded page helpers")
    void abstractServiceHelpersWork() {
        TestService service = new TestService();

        Assertions.assertThat(service.found(Optional.of("ok"), "missing")).isEqualTo("ok");
        Assertions.assertThatThrownBy(() -> service.found(Optional.empty(), "Kayıt yok"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Kayıt yok");

        Assertions.assertThat(service.nonBlank("  mermer  ", "Boş olamaz")).isEqualTo("mermer");
        Assertions.assertThatThrownBy(() -> service.nonBlank("   ", "Boş olamaz"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Boş olamaz");

        Assertions.assertThat(service.trimmedNull("  ")).isNull();
        Assertions.assertThat(service.trimmedNull(" a ")).isEqualTo("a");
        Assertions.assertThat(service.trimmedEmpty(null)).isEmpty();
        Assertions.assertThat(service.money(null)).isEqualByComparingTo(BigDecimal.ZERO);
        Assertions.assertThat(service.money(new BigDecimal("12.50"))).isEqualByComparingTo("12.50");

        Pageable defaultPage = service.page(-2, 0);
        Assertions.assertThat(defaultPage.getPageNumber()).isZero();
        Assertions.assertThat(defaultPage.getPageSize()).isEqualTo(25);

        Pageable clampedPage = service.page(3, 9999, Sort.by("id").descending());
        Assertions.assertThat(clampedPage.getPageNumber()).isEqualTo(3);
        Assertions.assertThat(clampedPage.getPageSize()).isEqualTo(200);
        Assertions.assertThat(clampedPage.getSort().isSorted()).isTrue();
    }

    @Test
    @DisplayName("BaseRepositoryImpl and AbstractCustomRepository share EntityManager state and guards")
    @SuppressWarnings("unchecked")
    void baseRepositoriesWork() {
        JpaEntityInformation<String, Long> entityInfo = Mockito.mock(JpaEntityInformation.class);
        Mockito.when(entityInfo.getJavaType()).thenReturn(String.class);
        EntityManager entityManager = Mockito.mock(EntityManager.class);
        EntityManagerFactory entityManagerFactory = Mockito.mock(EntityManagerFactory.class);
        Mockito.when(entityManager.getEntityManagerFactory()).thenReturn(entityManagerFactory);
        CriteriaBuilder criteriaBuilder = Mockito.mock(CriteriaBuilder.class);
        Mockito.when(entityManager.getCriteriaBuilder()).thenReturn(criteriaBuilder);

        BaseRepositoryImpl<String, Long> repository = new BaseRepositoryImpl<>(entityInfo, entityManager);
        Assertions.assertThat(repository.entityType()).isEqualTo(String.class);
        Assertions.assertThatThrownBy(() -> repository.findByIdOrThrow(null, "Bulunamadı"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bulunamadı");
        Assertions.assertThatThrownBy(() -> repository.requireExistsById(null, "Bulunamadı"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bulunamadı");

        Mockito.when(entityManager.find(String.class, 7L)).thenReturn("blok-7");
        Assertions.assertThat(repository.findByIdOrThrow(7L, "Bulunamadı")).isEqualTo("blok-7");

        TestCustomRepository custom = new TestCustomRepository(entityManager);
        Assertions.assertThat(custom.builder()).isSameAs(criteriaBuilder);
    }

    private static final class TestController extends AbstractController {
        void flashSuccess(RedirectAttributesModelMap redirect, String message) {
            addSuccessMessage(redirect, message);
        }

        void flashError(RedirectAttributesModelMap redirect, String message) {
            addErrorMessage(redirect, message);
        }

        void nav(ExtendedModelMap model, String nav) {
            setActiveNav(model, nav);
        }

        String go(String path) {
            return redirectTo(path);
        }
    }

    private static final class TestService extends AbstractService {
        <T> T found(Optional<T> candidate, String message) {
            return requireFound(candidate, message);
        }

        String nonBlank(String value, String message) {
            return requireNonBlank(value, message);
        }

        String trimmedNull(String value) {
            return trimToNull(value);
        }

        String trimmedEmpty(String value) {
            return trimToEmpty(value);
        }

        BigDecimal money(BigDecimal value) {
            return zeroIfNull(value);
        }

        Pageable page(int p, int s) {
            return boundedPage(p, s);
        }

        Pageable page(int p, int s, Sort sort) {
            return boundedPage(p, s, sort);
        }
    }

    private static final class TestCustomRepository extends AbstractCustomRepository {
        TestCustomRepository(EntityManager entityManager) {
            super(entityManager);
        }

        CriteriaBuilder builder() {
            return criteriaBuilder();
        }
    }
}
