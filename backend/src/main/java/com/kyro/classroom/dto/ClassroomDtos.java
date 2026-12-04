package com.kyro.classroom.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;
import java.util.List;

public final class ClassroomDtos {
    private ClassroomDtos() {}

    public record ClassroomRequest(
            @NotBlank(message = "Name is required.") @Size(max = 120, message = "Name must be at most 120 characters.") String name,
            @Size(max = 120) String subject) {}

    public record AddStudentRequest(@NotBlank @Email @Size(max = 254) String email) {}

    public record ClassroomResponse(Long id, String name, String subject, String joinCode, boolean active, long studentCount,
                                    Long teacherId, String teacherName, OffsetDateTime createdAt) {}

    public record MemberResponse(Long studentId, String name, String email, String addedBy, OffsetDateTime joinedAt) {}

    public record ClassroomDetailResponse(ClassroomResponse classroom, List<MemberResponse> members, long totalMembers) {}

    public record JoinCodeResponse(String newJoinCode) {}

    public record ActiveResponse(boolean active) {}

    public record BulkAddResponse(int addedCount, List<String> alreadyMembers, List<String> unmatchedEmails, List<String> invalidRows) {}

    public record StudentClassroomResponse(Long classroomId, String name, String subject, String teacher, OffsetDateTime joinedAt) {}

    public record JoinResponse(boolean joined, Long classroomId, String classroomName) {}
}
