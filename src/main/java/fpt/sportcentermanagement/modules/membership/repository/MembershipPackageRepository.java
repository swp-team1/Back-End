package fpt.sportcentermanagement.modules.membership.repository;

import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MembershipPackageRepository extends JpaRepository<MembershipPackage, Long> {

    List<MembershipPackage> findByIsActiveTrue();

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
