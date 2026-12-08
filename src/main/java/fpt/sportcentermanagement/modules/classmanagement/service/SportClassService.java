package fpt.sportcentermanagement.modules.classmanagement.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassRequest;
import fpt.sportcentermanagement.modules.classmanagement.dto.SportClassResponse;
import fpt.sportcentermanagement.modules.classmanagement.entity.SportClass;
import fpt.sportcentermanagement.modules.classmanagement.repository.SportClassRepository;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class SportClassService {

    private final SportClassRepository sportClassRepository;
    private final DisciplineRepository disciplineRepository;

    public SportClassService(
            SportClassRepository sportClassRepository,
            DisciplineRepository disciplineRepository) {
        this.sportClassRepository = sportClassRepository;
        this.disciplineRepository = disciplineRepository;
    }

    @Transactional(readOnly = true)
    public List<SportClassResponse> list(Long disciplineId, boolean activeOnly) {
        List<SportClass> classes;
        if (disciplineId != null) {
            classes = activeOnly
                    ? sportClassRepository.findByDisciplineIdAndIsActiveTrueAndDeletedAtIsNullOrderByNameAsc(disciplineId)
                    : sportClassRepository.findByDisciplineIdAndDeletedAtIsNullOrderByNameAsc(disciplineId);
        } else {
            classes = activeOnly
                    ? sportClassRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc()
                    : sportClassRepository.findByDeletedAtIsNullOrderByNameAsc();
        }
        return classes.stream().map(SportClassResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public SportClassResponse get(Long id) {
        return SportClassResponse.from(findActive(id));
    }

    @Transactional
    public SportClassResponse create(SportClassRequest request) {
        Discipline discipline = disciplineRepository.findByIdAndDeletedAtIsNull(request.disciplineId())
                .filter(d -> Boolean.TRUE.equals(d.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active discipline not found"));

        SportClass sportClass = new SportClass();
        sportClass.setName(request.name().trim());
        sportClass.setDescription(trimToNull(request.description()));
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(request.maxCapacity());
        sportClass.setIsActive(request.isActive() != null ? request.isActive() : Boolean.TRUE);
        return SportClassResponse.from(sportClassRepository.save(sportClass));
    }

    @Transactional
    public SportClassResponse update(Long id, SportClassRequest request) {
        SportClass sportClass = findActive(id);
        Discipline discipline = disciplineRepository.findByIdAndDeletedAtIsNull(request.disciplineId())
                .filter(d -> Boolean.TRUE.equals(d.getIsActive()))
                .orElseThrow(() -> new BusinessException(HttpStatus.BAD_REQUEST, "Active discipline not found"));

        sportClass.setName(request.name().trim());
        sportClass.setDescription(trimToNull(request.description()));
        sportClass.setDiscipline(discipline);
        sportClass.setMaxCapacity(request.maxCapacity());
        if (request.isActive() != null) {
            sportClass.setIsActive(request.isActive());
        }
        return SportClassResponse.from(sportClassRepository.save(sportClass));
    }

    @Transactional
    public void delete(Long id) {
        SportClass sportClass = findActive(id);
        sportClass.setIsActive(Boolean.FALSE);
        sportClass.softDelete(Instant.now());
        sportClassRepository.save(sportClass);
    }

    private SportClass findActive(Long id) {
        return sportClassRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Sport class", id));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
