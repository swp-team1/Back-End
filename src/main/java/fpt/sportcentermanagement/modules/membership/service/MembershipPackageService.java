package fpt.sportcentermanagement.modules.membership.service;

import fpt.sportcentermanagement.common.enums.PackageType;
import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageRequest;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageResponse;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class MembershipPackageService {

    public static final List<Integer> PT_DURATIONS = List.of(30, 45, 60, 90);
    public static final int DEFAULT_PT_DURATION_MINUTES = 60;

    private final MembershipPackageRepository packageRepository;

    public MembershipPackageService(MembershipPackageRepository packageRepository) {
        this.packageRepository = packageRepository;
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> listActivePackages() {
        return listActivePackages(null);
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> listActivePackages(PackageType packageType) {
        return packageRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc().stream()
                .filter(p -> packageType == null || p.getPackageType() == packageType)
                .map(MembershipPackageResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> listPackagesForManager() {
        return listPackagesForManager(null);
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> listPackagesForManager(PackageType packageType) {
        return packageRepository.findByDeletedAtIsNullOrderByNameAsc().stream()
                .filter(p -> packageType == null || p.getPackageType() == packageType)
                .map(MembershipPackageResponse::from)
                .toList();
    }

    @Transactional
    public MembershipPackageResponse create(MembershipPackageRequest request) {
        String name = request.name().trim();
        ensureUniqueName(name, null);
        MembershipPackage membershipPackage = new MembershipPackage();
        apply(membershipPackage, request, name, false);
        return MembershipPackageResponse.from(packageRepository.save(membershipPackage));
    }

    @Transactional
    public MembershipPackageResponse update(Long id, MembershipPackageRequest request) {
        MembershipPackage membershipPackage = getNonDeletedPackage(id);
        String name = request.name().trim();
        ensureUniqueName(name, id);
        apply(membershipPackage, request, name, true);
        return MembershipPackageResponse.from(packageRepository.save(membershipPackage));
    }

    @Transactional
    public void softDelete(Long id) {
        MembershipPackage membershipPackage = getNonDeletedPackage(id);
        membershipPackage.setIsActive(false);
        membershipPackage.softDelete(Instant.now());
        packageRepository.save(membershipPackage);
    }

    private MembershipPackage getNonDeletedPackage(Long id) {
        return packageRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Membership package", id));
    }

    private void ensureUniqueName(String name, Long excludedId) {
        boolean alreadyExists = excludedId == null
                ? packageRepository.existsByNameIgnoreCase(name)
                : packageRepository.existsByNameIgnoreCaseAndIdNot(name, excludedId);
        if (alreadyExists) {
            throw new BusinessException(HttpStatus.CONFLICT, "A membership package with this name already exists");
        }
    }

    private void apply(
            MembershipPackage membershipPackage,
            MembershipPackageRequest request,
            String name,
            boolean preserveOmittedType) {
        membershipPackage.setName(name);
        membershipPackage.setDescription(request.description());
        membershipPackage.setPrice(request.price());
        membershipPackage.setDurationDays(request.durationDays());
        membershipPackage.setIsActive(request.isActive());

        PackageType type = request.packageType() != null
                ? request.packageType()
                : preserveOmittedType && membershipPackage.getPackageType() != null
                        ? membershipPackage.getPackageType()
                        : PackageType.GROUP_CLASS;
        membershipPackage.setPackageType(type);
        Integer sessionLimit = request.sessionLimit() != null
                ? request.sessionLimit()
                : preserveOmittedType && type == PackageType.PERSONAL_TRAINING
                        ? membershipPackage.getSessionLimit()
                        : null;
        membershipPackage.setSessionLimit(sessionLimit);
        if (type == PackageType.PERSONAL_TRAINING) {
            if (sessionLimit == null) {
                throw new BusinessException(HttpStatus.BAD_REQUEST, "PT packages require a session limit");
            }
            int duration = request.sessionDurationMinutes() != null
                    ? request.sessionDurationMinutes()
                    : preserveOmittedType && membershipPackage.getSessionDurationMinutes() != null
                            ? membershipPackage.getSessionDurationMinutes()
                            : DEFAULT_PT_DURATION_MINUTES;
            if (!PT_DURATIONS.contains(duration)) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "PT session duration must be one of " + PT_DURATIONS + " minutes"
                );
            }
            membershipPackage.setSessionDurationMinutes(duration);
        } else {
            if (request.sessionDurationMinutes() != null) {
                throw new BusinessException(
                        HttpStatus.BAD_REQUEST,
                        "Session duration only applies to PT packages"
                );
            }
            membershipPackage.setSessionDurationMinutes(null);
        }
    }
}
