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

import java.util.List;

@Service
public class DisciplineService {

    private final DisciplineRepository disciplineRepository;

    public DisciplineService(DisciplineRepository disciplineRepository) {
        this.disciplineRepository = disciplineRepository;
    }

    @Transactional(readOnly = true)
    public List<DisciplineResponse> getActiveDisciplines() {
        return disciplineRepository.findByIsActiveTrue().stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<DisciplineResponse> getAllDisciplines() {
        return disciplineRepository.findAll().stream().map(this::toResponse).toList();
    }

    @Transactional
    public DisciplineResponse create(DisciplineRequest request) {
        ensureUniqueName(request.name(), null);
        Discipline discipline = new Discipline();
        apply(discipline, request);
        return toResponse(disciplineRepository.save(discipline));
    }

    @Transactional
    public DisciplineResponse update(Long id, DisciplineRequest request) {
        Discipline discipline = findById(id);
        ensureUniqueName(request.name(), id);
        apply(discipline, request);
        return toResponse(disciplineRepository.save(discipline));
    }

    @Transactional
    public void deactivate(Long id) {
        findById(id).setIsActive(Boolean.FALSE);
    }

    private Discipline findById(Long id) {
        return disciplineRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Discipline", id));
    }

    private void ensureUniqueName(String name, Long currentId) {
        boolean exists = currentId == null
                ? disciplineRepository.existsByNameIgnoreCase(name.trim())
                : disciplineRepository.existsByNameIgnoreCaseAndIdNot(name.trim(), currentId);
        if (exists) {
            throw new BusinessException(HttpStatus.CONFLICT, "Discipline name is already in use");
        }
    }

    private void apply(Discipline discipline, DisciplineRequest request) {
        discipline.setName(request.name().trim());
        discipline.setDescription(request.description());
        discipline.setIsActive(request.isActive());
    }

    private DisciplineResponse toResponse(Discipline discipline) {
        return new DisciplineResponse(
                discipline.getId(),
                discipline.getName(),
                discipline.getDescription(),
                discipline.getIsActive()
        );
    }
}
