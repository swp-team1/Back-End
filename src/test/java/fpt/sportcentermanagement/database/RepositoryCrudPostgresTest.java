package fpt.sportcentermanagement.database;

import fpt.sportcentermanagement.common.enums.AccountStatus;
import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.config.JpaConfig;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import fpt.sportcentermanagement.modules.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaConfig.class)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(named = "TEST_DB_URL", matches = "jdbc:postgresql://.+")
class RepositoryCrudPostgresTest {

    @Autowired private UserRepository userRepository;
    @Autowired private MembershipPackageRepository packageRepository;
    @Autowired private MemberSubscriptionRepository subscriptionRepository;
    @Autowired private DisciplineRepository disciplineRepository;

    @Test
    void supportsSaveFindAllFindByDerivedQueriesAndDelete() {
        User user = new User();
        user.setEmail("repo-test@sportscenter.local");
        user.setPassword("$2a$10$hash");
        user.setFullName("Repo Test");
        user.setRole(UserRole.MEMBER);
        user.setAccountStatus(AccountStatus.ACTIVE);
        User savedUser = userRepository.save(user);

        assertThat(userRepository.findByEmailIgnoreCase("REPO-TEST@SPORTSCENTER.LOCAL")).isPresent();
        assertThat(userRepository.existsByEmailIgnoreCase("repo-test@sportscenter.local")).isTrue();

        MembershipPackage activePkg = new MembershipPackage();
        activePkg.setName("Active Gold");
        activePkg.setPrice(new BigDecimal("999.00"));
        activePkg.setDurationDays(30);
        activePkg.setIsActive(true);
        packageRepository.save(activePkg);

        MembershipPackage inactivePkg = new MembershipPackage();
        inactivePkg.setName("Legacy Silver");
        inactivePkg.setPrice(new BigDecimal("500.00"));
        inactivePkg.setDurationDays(30);
        inactivePkg.setIsActive(false);
        packageRepository.save(inactivePkg);

        assertThat(packageRepository.findByIsActiveTrue())
                .extracting(MembershipPackage::getName)
                .containsExactly("Active Gold");

        MemberSubscription sub = new MemberSubscription();
        sub.setMember(savedUser);
        sub.setMembershipPackage(activePkg);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStartDate(LocalDate.of(2026, 12, 1));
        sub.setEndDate(LocalDate.of(2026, 12, 31));
        sub.setPriceAtPurchase(new BigDecimal("999.00"));
        sub.setDurationDaysAtPurchase(30);
        subscriptionRepository.save(sub);

        assertThat(subscriptionRepository.findByMemberIdAndStatus(savedUser.getId(), SubscriptionStatus.ACTIVE))
                .hasSize(1);

        Discipline discipline = new Discipline();
        discipline.setName("Yoga");
        Discipline savedDiscipline = disciplineRepository.save(discipline);
        assertThat(disciplineRepository.findAll()).hasSize(1);

        disciplineRepository.deleteById(savedDiscipline.getId());
        assertThat(disciplineRepository.findById(savedDiscipline.getId())).isEmpty();
    }
}
