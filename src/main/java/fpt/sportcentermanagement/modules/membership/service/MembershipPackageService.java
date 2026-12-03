package fpt.sportcentermanagement.modules.membership.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageRequest;
import fpt.sportcentermanagement.modules.membership.dto.MembershipPackageResponse;
import fpt.sportcentermanagement.modules.membership.entity.MembershipPackage;
import fpt.sportcentermanagement.modules.membership.repository.MembershipPackageRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class MembershipPackageService {

    private final MembershipPackageRepository membershipPackageRepository;

    public MembershipPackageService(MembershipPackageRepository membershipPackageRepository) {
        this.membershipPackageRepository = membershipPackageRepository;
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> getAvailablePackages() {
        return membershipPackageRepository.findByIsActiveTrue().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<MembershipPackageResponse> getAllPackages() {
        return membershipPackageRepository.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public MembershipPackageResponse createPackage(MembershipPackageRequest request) {
        ensureUniqueName(request.name(), null);
        MembershipPackage membershipPackage = new MembershipPackage();
        applyRequest(membershipPackage, request);
        return toResponse(membershipPackageRepository.save(membershipPackage));
    }

    @Transactional
    public MembershipPackageResponse updatePackage(Long packageId, MembershipPackageRequest request) {
        MembershipPackage membershipPackage = findPackage(packageId);
        ensureUniqueName(request.name(), packageId);
        applyRequest(membershipPackage, request);
        return toResponse(membershipPackageRepository.save(membershipPackage));
    }

    @Transactional
    public void deactivatePackage(Long packageId) {
        MembershipPackage membershipPackage = findPackage(packageId);
        membershipPackage.setIsActive(Boolean.FALSE);
    }

    private MembershipPackage findPackage(Long packageId) {
        return membershipPackageRepository.findById(packageId)
                .orElseThrow(() -> new ResourceNotFoundException("Membership package", packageId));
    }

    private void applyRequest(MembershipPackage membershipPackage, MembershipPackageRequest request) {
        membershipPackage.setName(request.name().trim());
        membershipPackage.setDescription(request.description());
        membershipPackage.setPrice(request.price());
        membershipPackage.setDurationDays(request.durationDays());
        membershipPackage.setSessionLimit(request.sessionLimit());
        membershipPackage.setIsActive(request.isActive());
    }

    private void ensureUniqueName(String name, Long packageId) {
        boolean alreadyExists = packageId == null
                ? membershipPackageRepository.existsByNameIgnoreCase(name.trim())
                : membershipPackageRepository.existsByNameIgnoreCaseAndIdNot(name.trim(), packageId);
        if (alreadyExists) {
            throw new BusinessException(HttpStatus.CONFLICT, "Membership package name is already in use");
        }
    }

    private MembershipPackageResponse toResponse(MembershipPackage membershipPackage) {
        return new MembershipPackageResponse(
                membershipPackage.getId(),
                membershipPackage.getName(),
                membershipPackage.getDescription(),
                membershipPackage.getPrice(),
                membershipPackage.getDurationDays(),
                membershipPackage.getSessionLimit(),
                membershipPackage.getIsActive()
        );
    }
}
