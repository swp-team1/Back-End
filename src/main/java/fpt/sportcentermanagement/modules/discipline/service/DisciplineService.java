package fpt.sportcentermanagement.modules.discipline.service;

import fpt.sportcentermanagement.common.exception.BusinessException;
import fpt.sportcentermanagement.common.exception.ResourceNotFoundException;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineRequest;
import fpt.sportcentermanagement.modules.discipline.dto.DisciplineResponse;
import fpt.sportcentermanagement.modules.discipline.entity.Discipline;
import fpt.sportcentermanagement.modules.discipline.repository.DisciplineRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class DisciplineService {

    private final DisciplineRepository disciplineRepository;

    public DisciplineService(DisciplineRepository disciplineRepository) {
        this.disciplineRepository = disciplineRepository;
    }

    @Transactional(readOnly = true)
    public List<DisciplineResponse> list(boolean activeOnly) {
        List<Discipline> items = activeOnly
                ? disciplineRepository.findByIsActiveTrueAndDeletedAtIsNullOrderByNameAsc()
                : disciplineRepository.findByDeletedAtIsNullOrderByNameAsc();
        return items.stream().map(DisciplineResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public DisciplineResponse get(Long id) {
        return DisciplineResponse.from(findActive(id));
    }

    @Transactional
    public DisciplineResponse create(DisciplineRequest request) {
        String name = request.name().trim();
        if (disciplineRepository.existsByNameIgnoreCase(name)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Discipline with this name already exists");
        }
        Discipline discipline = new Discipline();
        discipline.setName(name);
        discipline.setDescription(trimToNull(request.description()));
        discipline.setIsActive(request.isActive() != null ? request.isActive() : Boolean.TRUE);
        return DisciplineResponse.from(disciplineRepository.save(discipline));
    }

    @Transactional
    public DisciplineResponse update(Long id, DisciplineRequest request) {
        Discipline discipline = findActive(id);
        String name = request.name().trim();
        if (disciplineRepository.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new BusinessException(HttpStatus.CONFLICT, "Discipline with this name already exists");
        }
        discipline.setName(name);
        discipline.setDescription(trimToNull(request.description()));
        if (request.isActive() != null) {
            discipline.setIsActive(request.isActive());
        }
        return DisciplineResponse.from(disciplineRepository.save(discipline));
    }

    @Transactional
    public void delete(Long id) {
        Discipline discipline = findActive(id);
        discipline.setIsActive(Boolean.FALSE);
        discipline.softDelete(Instant.now());
        disciplineRepository.save(discipline);
    }

    private Discipline findActive(Long id) {
        return disciplineRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ResourceNotFoundException("Discipline", id));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
