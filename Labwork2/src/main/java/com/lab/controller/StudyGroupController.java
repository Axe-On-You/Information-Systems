package com.lab.controller;

import lombok.RequiredArgsConstructor;
import com.lab.model.StudyGroup;
import com.lab.service.StudyGroupService;
import org.springframework.data.domain.Page;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import com.lab.repository.StudyGroupSpecifications.GroupFilter;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/study-groups")
@RequiredArgsConstructor
public class StudyGroupController {

    private static final Set<String> ALLOWED_PARAMETERS = Set.of(
            "page", "size", "sortBy", "asc", "name", "formOfEducation", "semesterEnum", "groupAdmin.name");

    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of(
            "id",
            "name",
            "formOfEducation",
            "semesterEnum",
            "groupAdmin.name"
    );

    private final StudyGroupService studyGroupService;

    @PostMapping
    public StudyGroup create(@Valid @RequestBody GroupRequest request) {
        if (request.id() != null || request.version() != null || request.coordinates().id() != null) {
            throw new IllegalArgumentException("Для новой группы сервер назначает ID и версию");
        }
        if (request.creationDate() != null) {
            throw new IllegalArgumentException("Дату создания новой группы назначает сервер");
        }
        return studyGroupService.save(request.toGroup(), request.advisorId());
    }

    @GetMapping("/{id}")
    public StudyGroup getById(@PathVariable("id") Long id) {
        return studyGroupService.findById(id);
    }

    @PutMapping("/{id}")
    public StudyGroup update(@PathVariable("id") Long id, @Valid @RequestBody GroupRequest request) {
        return studyGroupService.update(id, request.version(), request.toGroup(), request.advisorId());
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable("id") Long id, @RequestParam("version") Long version) {
        studyGroupService.delete(id, version);
    }

    @GetMapping
    public GroupPage getAll(
            @RequestParam(name = "page", defaultValue = "1") @Min(1) int page,
            @RequestParam(name = "size", defaultValue = "10") @Min(1) @Max(100) int size,
            @RequestParam(name = "sortBy", defaultValue = "id") String sortBy,
            @RequestParam(name = "asc", defaultValue = "true") String asc,
            @RequestParam Map<String, String> params) {
        for (String parameter : params.keySet()) {
            if (!ALLOWED_PARAMETERS.contains(parameter)) {
                throw new IllegalArgumentException("Недопустимый параметр: " + parameter);
            }
            if (Set.of("page", "size", "sortBy", "asc").contains(parameter)
                    && params.get(parameter).isEmpty()) {
                throw new IllegalArgumentException("Параметр не должен быть пустым: " + parameter);
            }
        }
        if (!ALLOWED_SORT_FIELDS.contains(sortBy)) {
            throw new IllegalArgumentException("Недопустимое поле сортировки: " + sortBy);
        }
        if (!"true".equalsIgnoreCase(asc) && !"false".equalsIgnoreCase(asc)) {
            throw new IllegalArgumentException("Параметр asc должен быть true или false");
        }
        Page<StudyGroup> result = studyGroupService.findAll(GroupFilter.fromParameters(params),
                page, size, sortBy, Boolean.parseBoolean(asc));
        return new GroupPage(result.getContent(), result.getTotalElements());
    }

    public record GroupPage(List<StudyGroup> data, long total) {}

    @GetMapping("/special/count-by-admin/{adminId}")
    public Map<String, Long> countByAdmin(@PathVariable("adminId") Long adminId) {
        long count = studyGroupService.countByGroupAdmin(adminId);
        return Map.of("count", count);
    }

    @GetMapping("/special/count-should-be-expelled-greater")
    public Map<String, Long> countShouldBeExpelledGreater(@RequestParam("value") int value) {
        long count = studyGroupService.countByShouldBeExpelledGreaterThan(value);
        return Map.of("count", count);
    }

    @GetMapping("/special/admin-less-than/{adminId}")
    public List<StudyGroup> getAdminLessThan(@PathVariable("adminId") Long adminId) {
        return studyGroupService.findByGroupAdminLessThan(adminId);
    }

    @PostMapping("/{id}/expel-all")
    public void expelAll(@PathVariable("id") Long id) {
        studyGroupService.expelAllStudents(id);
    }

    @PostMapping("/transfer")
    public void transfer(
            @RequestParam("sourceId") Long sourceId,
            @RequestParam("targetId") Long targetId
    ) {
        studyGroupService.transferStudents(sourceId, targetId);
    }
}
