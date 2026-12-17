package fpt.sportcentermanagement.api;

import fpt.sportcentermanagement.common.enums.SubscriptionStatus;
import fpt.sportcentermanagement.common.enums.UserRole;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.subscription.entity.MemberSubscription;
import fpt.sportcentermanagement.modules.subscription.repository.MemberSubscriptionRepository;
import fpt.sportcentermanagement.modules.user.entity.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.ActiveProfiles;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("pgtest")
@EnabledIfEnvironmentVariable(
        named = "TEST_DB_URL",
        matches = "jdbc:postgresql://(localhost|127\\.0\\.0\\.1):\\d+/sports_center_test(?:\\?.*)?"
)
class MembershipSubscriptionApiPostgresTest extends PostgresApiTestSupport {

    @Autowired
    private MemberSubscriptionRepository subscriptionRepository;

    @Test
    void managerManagesPackagesAndMemberCanBuyAndRenewAfterCurrentPeriod() throws Exception {
        String managerEmail = uniqueEmail("package-manager");
        createUser(UserRole.MANAGER, managerEmail);
        String managerToken = login(managerEmail, PASSWORD);

        String packageName = "Member package " + UUID.randomUUID();
        JsonNode packageResponse = exchange(
                HttpMethod.POST,
                "/api/v1/membership-packages",
                managerToken,
                packageRequest(packageName),
                201
        );
        long packageId = packageResponse.path("data").path("id").asLong();

        JsonNode updatedPackage = exchange(
                HttpMethod.PUT,
                "/api/v1/membership-packages/" + packageId,
                managerToken,
                packageRequest(packageName),
                200
        );
        assertThat(updatedPackage.path("data").path("name").asText()).isEqualTo(packageName);

        JsonNode publicPackages = exchange(
                HttpMethod.GET,
                "/api/v1/membership-packages",
                null,
                null,
                200
        );
        assertThat(hasPackageId(publicPackages, packageId)).isTrue();

        JsonNode managerPackages = exchange(
                HttpMethod.GET,
                "/api/v1/membership-packages/manage",
                managerToken,
                null,
                200
        );
        assertThat(hasPackageId(managerPackages, packageId)).isTrue();

        String memberEmail = uniqueEmail("subscription-member");
        long memberId = Long.parseLong(registerMember(memberEmail));
        verifyUserEmail(memberEmail);
        String memberToken = login(memberEmail, PASSWORD);
        JsonNode purchaseResponse = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions",
                memberToken,
                Map.of("membershipPackageId", packageId),
                201
        );
        long subscriptionId = purchaseResponse.path("data").path("id").asLong();
        assertThat(purchaseResponse.path("data").path("status").asText())
                .isEqualTo(SubscriptionStatus.PENDING_PAYMENT.name());

        MemberSubscription current = subscriptionRepository.findById(subscriptionId).orElseThrow();
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        current.setStatus(SubscriptionStatus.ACTIVE);
        current.setStartDate(today.minusDays(27));
        current.setEndDate(today.plusDays(2));
        subscriptionRepository.saveAndFlush(current);

        JsonNode renewalResponse = exchange(
                HttpMethod.POST,
                "/api/v1/subscriptions/" + subscriptionId + "/renew",
                memberToken,
                null,
                201
        );
        assertThat(renewalResponse.path("data").path("status").asText())
                .isEqualTo(SubscriptionStatus.PENDING_PAYMENT.name());
        assertThat(renewalResponse.path("data").path("startDate").asText())
                .isEqualTo(today.plusDays(3).toString());
        assertThat(renewalResponse.path("data").path("endDate").asText())
                .isEqualTo(today.plusDays(32).toString());

        long secondPackageId = exchange(
                HttpMethod.POST,
                "/api/v1/membership-packages",
                managerToken,
                packageRequest("Delete me " + UUID.randomUUID()),
                201
        ).path("data").path("id").asLong();
        exchange(
                HttpMethod.DELETE,
                "/api/v1/membership-packages/" + secondPackageId,
                managerToken,
                null,
                200
        );
        JsonNode activePackagesAfterDelete = exchange(
                HttpMethod.GET,
                "/api/v1/membership-packages",
                null,
                null,
                200
        );
        assertThat(hasPackageId(activePackagesAfterDelete, secondPackageId)).isFalse();
    }

    private boolean hasPackageId(JsonNode response, long packageId) {
        for (JsonNode membershipPackage : response.path("data")) {
            if (membershipPackage.path("id").asLong() == packageId) {
                return true;
            }
        }
        return false;
    }

    private Map<String, Object> packageRequest(String name) {
        return Map.of(
                "name", name,
                "description", "Integration test package",
                "price", 120000,
                "durationDays", 30,
                "sessionLimit", 5,
                "isActive", true
        );
    }
}
