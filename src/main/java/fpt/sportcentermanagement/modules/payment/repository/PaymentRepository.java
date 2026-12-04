package fpt.sportcentermanagement.modules.payment.repository;

import fpt.sportcentermanagement.modules.payment.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    List<Payment> findBySubscriptionId(Long subscriptionId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
}
