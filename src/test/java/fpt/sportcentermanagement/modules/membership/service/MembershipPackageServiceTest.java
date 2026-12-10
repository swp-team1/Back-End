package fpt.sportcentermanagement.modules.membership.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageRequest;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MembershipPackageServiceTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
    private final MembershipPackageRepository repository = mock(MembershipPackageRepository.class);
    private final MembershipPackageService service = new MembershipPackageService(repository);

    @Test
    void createsPackageAfterTrimmingNameAndPreservesTerms() {
        when(repository.existsByNameIgnoreCase("Gold")).thenReturn(false);
        when(repository.save(any(MembershipPackage.class))).thenAnswer(invocation -> {
            MembershipPackage membershipPackage = invocation.getArgument(0);
            membershipPackage.setId(12L);
            return membershipPackage;
        });

        var response = service.create(request(" Gold "));

        assertThat(response.id()).isEqualTo(12L);
        assertThat(response.name()).isEqualTo("Gold");
        assertThat(response.price()).isEqualByComparingTo("250000");
        assertThat(response.durationDays()).isEqualTo(30);
        assertThat(response.sessionLimit()).isEqualTo(8);
    }

    @Test
    void rejectsDuplicatePackageName() {
        when(repository.existsByNameIgnoreCase("Gold")).thenReturn(true);

        assertThatThrownBy(() -> service.create(request("Gold")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void priceValidationRejectsFractionalVndButAllowsWholeAmountWithDecimalScale() {
        MembershipPackageRequest fractional = new MembershipPackageRequest(
                "Gold",
                "Membership package",
                new BigDecimal("250000.50"),
                30,
                8,
                true
        );
        MembershipPackageRequest wholeAmount = new MembershipPackageRequest(
                "Gold",
                "Membership package",
                new BigDecimal("250000.00"),
                30,
                8,
                true
        );

        assertThat(validator.validate(fractional))
                .anySatisfy(violation -> assertThat(violation.getMessage())
                        .contains("whole-number VND"));
        assertThat(validator.validate(wholeAmount)).isEmpty();
    }

    @Test
    void softDeleteDisablesAndMarksPackageDeleted() {
        MembershipPackage membershipPackage = new MembershipPackage();
        membershipPackage.setId(12L);
        membershipPackage.setIsActive(true);
        when(repository.findByIdAndDeletedAtIsNull(12L)).thenReturn(Optional.of(membershipPackage));

        service.softDelete(12L);

        assertThat(membershipPackage.getIsActive()).isFalse();
        assertThat(membershipPackage.getDeletedAt()).isNotNull();
        verify(repository).save(membershipPackage);
    }

    private MembershipPackageRequest request(String name) {
        return new MembershipPackageRequest(
                name,
                "Membership package",
                new BigDecimal("250000"),
                30,
                8,
                true
        );
    }
}
