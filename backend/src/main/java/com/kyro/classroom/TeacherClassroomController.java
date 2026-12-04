package com.kyro.classroom;

import com.kyro.classroom.dto.ClassroomDtos.*;
import com.kyro.common.ApiException;
import com.kyro.common.PageResponse;
import com.kyro.common.Paging;
import com.kyro.common.uploads.UploadValidator;
import com.kyro.security.SessionUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Set;

@RestController
@RequestMapping("/api/teacher/classrooms")
@RequiredArgsConstructor
public class TeacherClassroomController {

    private static final Set<String> SORT = Set.of("name", "createdAt", "subject");

    private final ClassroomService service;
    private final UploadValidator uploads;

    @GetMapping
    public PageResponse<ClassroomResponse> list(@AuthenticationPrincipal SessionUser me,
                                                @RequestParam(required = false) Integer page,
                                                @RequestParam(required = false) Integer size,
                                                @RequestParam(required = false) String sort) {
        return service.list(me, Paging.of(page, size, sort, SORT, Sort.by("name")));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClassroomResponse create(@AuthenticationPrincipal SessionUser me, @Valid @RequestBody ClassroomRequest req) {
        return service.create(me, req);
    }

    @GetMapping("/{id}")
    public ClassroomDetailResponse detail(@AuthenticationPrincipal SessionUser me, @PathVariable Long id,
                                          @RequestParam(required = false) Integer page, @RequestParam(required = false) Integer size) {
        return service.detail(me, id, Paging.of(page, size == null ? 100 : size, null, Set.of(), Sort.by("joinedAt")));
    }

    @PutMapping("/{id}")
    public ClassroomResponse update(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody ClassroomRequest req) {
        return service.update(me, id, req);
    }

    @PostMapping("/{id}/regenerate-code")
    public JoinCodeResponse regenerate(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.regenerateCode(me, id);
    }

    @PostMapping("/{id}/archive")
    public ActiveResponse archive(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.setActive(me, id, false);
    }

    @PostMapping("/{id}/reactivate")
    public ActiveResponse reactivate(@AuthenticationPrincipal SessionUser me, @PathVariable Long id) {
        return service.setActive(me, id, true);
    }

    @PostMapping("/{id}/students")
    public MemberResponse addStudent(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @Valid @RequestBody AddStudentRequest req) {
        return service.addStudent(me, id, req.email());
    }

    @DeleteMapping("/{id}/students/{studentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeStudent(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @PathVariable Long studentId) {
        service.removeStudent(me, id, studentId);
    }

    @PostMapping("/{id}/bulk-add")
    public BulkAddResponse bulkAdd(@AuthenticationPrincipal SessionUser me, @PathVariable Long id, @RequestParam("file") MultipartFile file) {
        uploads.requireCsv(file);
        try {
            return service.bulkAdd(me, id, file.getInputStream());
        } catch (IOException e) {
            throw ApiException.badRequest("Could not read that CSV file.");
        }
    }
}
