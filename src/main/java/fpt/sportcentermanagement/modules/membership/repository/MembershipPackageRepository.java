package fpt.sportcentermanagement.modules.membership.repository;

import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MembershipPackageRepository extends JpaRepository<MembershipPackage, Long> {

    List<MembershipPackage> findByIsActiveTrue();

    List<MembershipPackage> findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc();

    List<MembershipPackage> findByDeletedAtIsNullOrderByNameAsc();

    Optional<MembershipPackage> findByIdAndDeletedAtIsNull(Long id);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
}
