package com.kanso.service;

import com.kanso.domain.*;
import com.kanso.dto.JiraDto;
import com.kanso.dto.Requests.*;
import com.kanso.dto.Views.CarryForwardResult;
import com.kanso.dto.Views.LatestUpdate;
import com.kanso.repository.*;
import com.kanso.security.CurrentUser;
import com.kanso.web.ApiException;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
@Transactional
public class JiraService {

    private final JiraRepository jiras;
    private final ProjectRepository projects;
    private final UserRepository users;
    private final OpenPointRepository openPoints;
    private final BlockerRepository blockers;
    private final DocumentRepository documents;
    private final WorklogRepository worklogs;
    private final AuditService audit;
    private final NotificationService notifications;
    private final CurrentUser currentUser;
    private final JiraAccess access;

    // ---------- queries ----------

    @Transactional(readOnly = true)
    public List<JiraDto> search(String month, Phase phase, Long projectId, String text, boolean mine) {
        Long userId = currentUser.get().getId();
        Specification<Jira> spec = (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (month != null && !month.isBlank()) {
                predicates.add(cb.equal(root.get("month"), month));
            }
            if (phase != null) {
                predicates.add(cb.equal(root.get("phase"), phase));
            }
            if (projectId != null) {
                predicates.add(cb.equal(root.get("project").get("id"), projectId));
            }
            if (text != null && !text.isBlank()) {
                String like = "%" + text.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("jiraKey")), like),
                        cb.like(cb.lower(root.get("title")), like)));
            }
            if (mine) {
                predicates.add(cb.or(
                        cb.equal(root.join("assignedBa", JoinType.LEFT).get("id"), userId),
                        cb.equal(root.join("assignedDeveloper", JoinType.LEFT).get("id"), userId),
                        cb.equal(root.join("assignedTester", JoinType.LEFT).get("id"), userId)));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
        List<Jira> found = jiras.findAll(spec, Sort.by(Sort.Direction.DESC, "createdAt"));
        Map<Long, Long> pointCounts = toMap(openPoints.countOpenGroupedByJira());
        Map<Long, Long> blockerCounts = toMap(blockers.countOpenGroupedByJira());
        Map<Long, WorklogEntry> latest = new HashMap<>();
        worklogs.findLatestPerJira().forEach(w -> latest.put(w.getJira().getId(), w));
        return found.stream()
                .map(j -> JiraDto.of(j, pointCounts.getOrDefault(j.getId(), 0L), blockerCounts.getOrDefault(j.getId(), 0L),
                        LatestUpdate.of(latest.get(j.getId()))))
                .toList();
    }

    @Transactional(readOnly = true)
    public JiraDto get(Long id) {
        return toDto(find(id));
    }

    @Transactional(readOnly = true)
    public List<String> months() {
        return jiras.findDistinctMonths();
    }

    // ---------- create / update ----------

    public JiraDto create(JiraDetails req) {
        User actor = currentUser.get();
        if (jiras.existsByJiraKeyIgnoreCase(req.jiraKey().trim())) {
            throw ApiException.conflict("A Jira with key " + req.jiraKey() + " already exists");
        }
        Jira j = new Jira();
        j.setJiraKey(req.jiraKey().trim().toUpperCase());
        j.setTitle(req.title());
        j.setDescription(req.description());
        if (req.type() != null) j.setType(req.type());
        if (req.priority() != null) j.setPriority(req.priority());
        j.setSprint(req.sprint());
        j.setReleaseName(req.releaseName());
        j.setClientName(req.clientName());
        j.setBusinessInfo(req.businessInfo());
        j.setEstimationHours(req.estimationHours());
        if (req.complexity() != null) j.setComplexity(req.complexity());
        j.setStoryPoints(req.storyPoints());
        j.setProject(projects.findById(req.projectId()).orElseThrow(() -> ApiException.badRequest("Unknown project")));
        String month = req.month() != null ? req.month() : YearMonth.now().toString();
        j.setMonth(month);
        j.setCreatedMonth(month);
        j.setDueDate(req.dueDate());
        j.setAssignedBa(resolveUser(req.assignedBaId(), Role.BUSINESS_ANALYST));
        j.setAssignedDeveloper(resolveUser(req.assignedDeveloperId(), Role.DEVELOPER));
        j.setAssignedTester(resolveUser(req.assignedTesterId(), Role.TESTER));
        jiras.save(j);
        audit.record(j, actor, "CREATED", null, null, j.getTitle());
        notifyAssignees(j, actor, "Assigned to " + j.getJiraKey() + ": " + j.getTitle());
        return toDto(j);
    }

    /** Updates core fields. The key, month and assignments are changed through their own operations. */
    public JiraDto update(Long id, JiraDetails req) {
        Jira j = find(id);
        User actor = currentUser.get();
        apply(j, actor, "title", j.getTitle(), req.title(), j::setTitle);
        apply(j, actor, "description", j.getDescription(), req.description(), j::setDescription);
        apply(j, actor, "type", j.getType(), req.type(), j::setType);
        apply(j, actor, "priority", j.getPriority(), req.priority(), j::setPriority);
        apply(j, actor, "sprint", j.getSprint(), req.sprint(), j::setSprint);
        apply(j, actor, "release", j.getReleaseName(), req.releaseName(), j::setReleaseName);
        apply(j, actor, "client", j.getClientName(), req.clientName(), j::setClientName);
        apply(j, actor, "businessInfo", j.getBusinessInfo(), req.businessInfo(), j::setBusinessInfo);
        apply(j, actor, "estimationHours", j.getEstimationHours(), req.estimationHours(), j::setEstimationHours);
        apply(j, actor, "complexity", j.getComplexity(), req.complexity(), j::setComplexity);
        apply(j, actor, "storyPoints", j.getStoryPoints(), req.storyPoints(), j::setStoryPoints);
        apply(j, actor, "dueDate", j.getDueDate(), req.dueDate(), j::setDueDate);
        if (req.projectId() != null && !req.projectId().equals(j.getProject().getId())) {
            Project p = projects.findById(req.projectId()).orElseThrow(() -> ApiException.badRequest("Unknown project"));
            audit.record(j, actor, "UPDATED", "project", j.getProject().getName(), p.getName());
            j.setProject(p);
        }
        return toDto(j);
    }

    public JiraDto assign(Long id, Assignment req) {
        Jira j = find(id);
        User actor = currentUser.get();
        reassign(j, actor, "assignedBa", j.getAssignedBa(), resolveUser(req.baId(), Role.BUSINESS_ANALYST), j::setAssignedBa);
        reassign(j, actor, "assignedDeveloper", j.getAssignedDeveloper(), resolveUser(req.developerId(), Role.DEVELOPER), j::setAssignedDeveloper);
        reassign(j, actor, "assignedTester", j.getAssignedTester(), resolveUser(req.testerId(), Role.TESTER), j::setAssignedTester);
        return toDto(j);
    }

    // ---------- role sections ----------

    public JiraDto updateDesign(Long id, DesignUpdate req) {
        Jira j = find(id);
        User actor = currentUser.get();
        access.requireAssigned(j, actor, Role.BUSINESS_ANALYST);
        apply(j, actor, "designStatus", j.getDesignStatus(), req.designStatus(), j::setDesignStatus);
        apply(j, actor, "fsdLink", j.getFsdLink(), req.fsdLink(), j::setFsdLink);
        apply(j, actor, "designChangesCount", j.getDesignChangesCount(), req.designChangesCount(), j::setDesignChangesCount);
        apply(j, actor, "designPlannedDate", j.getDesignPlannedDate(), req.designPlannedDate(), j::setDesignPlannedDate);
        apply(j, actor, "designActualDate", j.getDesignActualDate(), req.designActualDate(), j::setDesignActualDate);
        if (j.getDesignStatus() == WorkStatus.COMPLETED && j.getDesignActualDate() == null) {
            j.setDesignActualDate(LocalDate.now());
            audit.record(j, actor, "UPDATED", "designActualDate", null, j.getDesignActualDate());
        }
        return toDto(j);
    }

    public JiraDto updateDevelopment(Long id, DevelopmentUpdate req) {
        Jira j = find(id);
        User actor = currentUser.get();
        access.requireAssigned(j, actor, Role.DEVELOPER);
        CodeReviewStatus previousReview = j.getCodeReviewStatus();
        apply(j, actor, "devStatus", j.getDevStatus(), req.devStatus(), j::setDevStatus);
        apply(j, actor, "codeReviewStatus", previousReview, req.codeReviewStatus(), j::setCodeReviewStatus);
        apply(j, actor, "devPlannedDate", j.getDevPlannedDate(), req.devPlannedDate(), j::setDevPlannedDate);
        apply(j, actor, "devActualDate", j.getDevActualDate(), req.devActualDate(), j::setDevActualDate);
        apply(j, actor, "technicalNotes", j.getTechnicalNotes(), req.technicalNotes(), j::setTechnicalNotes);
        if (previousReview != CodeReviewStatus.REJECTED && j.getCodeReviewStatus() == CodeReviewStatus.REJECTED) {
            j.setCodeReviewRejections(j.getCodeReviewRejections() + 1);
            notifications.notifyJiraTeam(j, actor, "CODE_REVIEW_REJECTED", j.getJiraKey() + ": code review was rejected", true);
        }
        if (j.getDevStatus() == WorkStatus.COMPLETED && j.getDevActualDate() == null) {
            j.setDevActualDate(LocalDate.now());
            audit.record(j, actor, "UPDATED", "devActualDate", null, j.getDevActualDate());
        }
        return toDto(j);
    }

    public JiraDto updateTesting(Long id, TestingUpdate req) {
        Jira j = find(id);
        User actor = currentUser.get();
        access.requireAssigned(j, actor, Role.TESTER);
        apply(j, actor, "testCaseStatus", j.getTestCaseStatus(), req.testCaseStatus(), j::setTestCaseStatus);
        apply(j, actor, "testCompletionPercent", j.getTestCompletionPercent(), req.testCompletionPercent(), j::setTestCompletionPercent);
        apply(j, actor, "defectCount", j.getDefectCount(), req.defectCount(), j::setDefectCount);
        apply(j, actor, "uatDefects", j.getUatDefects(), req.uatDefects(), j::setUatDefects);
        apply(j, actor, "prodDefects", j.getProdDefects(), req.prodDefects(), j::setProdDefects);
        apply(j, actor, "testPlannedDate", j.getTestPlannedDate(), req.testPlannedDate(), j::setTestPlannedDate);
        apply(j, actor, "testActualDate", j.getTestActualDate(), req.testActualDate(), j::setTestActualDate);
        apply(j, actor, "testExecutionHours", j.getTestExecutionHours(), req.testExecutionHours(), j::setTestExecutionHours);
        return toDto(j);
    }

    // ---------- workflow ----------

    /**
     * Moves a Jira between phases. Assigned team members may only advance one phase from the phase
     * they own; admins may move to any phase (moving backwards counts as a reopen).
     */
    public JiraDto transition(Long id, Phase target) {
        Jira j = find(id);
        User actor = currentUser.get();
        Phase from = j.getPhase();
        if (from == target) {
            throw ApiException.badRequest("Jira is already in phase " + target);
        }
        if (actor.getRole() != Role.ADMIN) {
            Role owner = switch (from) {
                case DESIGN -> Role.BUSINESS_ANALYST;
                case DEVELOPMENT -> Role.DEVELOPER;
                case TESTING, UAT -> Role.TESTER;
                default -> null;
            };
            if (target.ordinal() != from.ordinal() + 1 || owner == null) {
                throw ApiException.forbidden("Only an admin can move this Jira from " + from + " to " + target);
            }
            access.requireAssigned(j, actor, owner);
        }
        boolean forward = target.isAfter(from);
        if (forward && from == Phase.DESIGN) {
            boolean hasFsd = (j.getFsdLink() != null && !j.getFsdLink().isBlank())
                    || documents.existsByJiraIdAndDocType(j.getId(), DocType.FSD);
            if (!hasFsd) {
                throw ApiException.badRequest("Attach or link the FSD before leaving the Design phase");
            }
            if (openPoints.countByJiraIdAndStatus(j.getId(), ItemStatus.OPEN) > 0) {
                throw ApiException.badRequest("Resolve all open points before leaving the Design phase");
            }
        }
        if (forward && from == Phase.DEVELOPMENT && blockers.countByJiraIdAndStatus(j.getId(), ItemStatus.OPEN) > 0) {
            throw ApiException.badRequest("Resolve all blockers before submitting for testing");
        }

        applyPhaseChange(j, target, actor);
        notifications.notifyJiraTeam(j, actor, "STATUS_CHANGED",
                j.getJiraKey() + " moved from " + from + " to " + target + " by " + actor.getName(), true);
        return toDto(j);
    }

    /**
     * Changes the phase and its side effects (section statuses, reopen count, completion date, progress)
     * without checking workflow rules. Callers must authorise the change; used by transitions and imports.
     */
    public void applyPhaseChange(Jira j, Phase target, User actor) {
        Phase from = j.getPhase();
        j.setPhase(target);
        audit.record(j, actor, "PHASE_CHANGED", "phase", from, target);
        if (target.isAfter(from)) {
            if (from == Phase.DESIGN) {
                markDesignComplete(j, actor);
            }
            if (target.isAfter(Phase.DEVELOPMENT) && from.ordinal() <= Phase.DEVELOPMENT.ordinal()) {
                markDevelopmentComplete(j, actor);
            }
        } else if (from.isAfter(Phase.DEVELOPMENT) && target.ordinal() <= Phase.DEVELOPMENT.ordinal()) {
            j.setReopenCount(j.getReopenCount() + 1);
        }
        if (target.isDone() && j.getCompletedAt() == null) {
            j.setCompletedAt(java.time.Instant.now());
        } else if (!target.isDone()) {
            j.setCompletedAt(null);
        }
        if (target.isDone()) {
            audit.change(j, actor, "UPDATED", "progressPercent", j.getProgressPercent(), 100, j::setProgressPercent);
        }
    }

    // ---------- month transition ----------

    /** Moves every open (not deployed/closed) Jira from one month to the next, keeping owners, status and history. */
    public CarryForwardResult carryForward(String fromMonth, String toMonth) {
        if (fromMonth.equals(toMonth)) {
            throw ApiException.badRequest("Source and target month must differ");
        }
        User actor = currentUser.get();
        List<Jira> open = jiras.findByMonth(fromMonth).stream().filter(j -> !j.getPhase().isDone()).toList();
        for (Jira j : open) {
            j.setMonth(toMonth);
            j.setCarryForwardCount(j.getCarryForwardCount() + 1);
            audit.record(j, actor, "CARRIED_FORWARD", "month", fromMonth, toMonth);
        }
        return new CarryForwardResult(fromMonth, toMonth, open.size());
    }

    // ---------- helpers ----------

    private void markDesignComplete(Jira j, User actor) {
        if (j.getDesignStatus() != WorkStatus.COMPLETED) {
            audit.record(j, actor, "UPDATED", "designStatus", j.getDesignStatus(), WorkStatus.COMPLETED);
            j.setDesignStatus(WorkStatus.COMPLETED);
        }
        if (j.getDesignActualDate() == null) {
            j.setDesignActualDate(LocalDate.now());
        }
    }

    private void markDevelopmentComplete(Jira j, User actor) {
        if (j.getDevStatus() != WorkStatus.COMPLETED) {
            audit.record(j, actor, "UPDATED", "devStatus", j.getDevStatus(), WorkStatus.COMPLETED);
            j.setDevStatus(WorkStatus.COMPLETED);
        }
        if (j.getDevActualDate() == null) {
            j.setDevActualDate(LocalDate.now());
        }
    }

    private Jira find(Long id) {
        return jiras.findById(id).orElseThrow(() -> ApiException.notFound("Jira"));
    }

    private JiraDto toDto(Jira j) {
        return JiraDto.of(j,
                openPoints.countByJiraIdAndStatus(j.getId(), ItemStatus.OPEN),
                blockers.countByJiraIdAndStatus(j.getId(), ItemStatus.OPEN),
                LatestUpdate.of(worklogs.findFirstByJiraIdOrderByIdDesc(j.getId()).orElse(null)));
    }

    private User resolveUser(Long id, Role expected) {
        if (id == null) {
            return null;
        }
        User user = users.findById(id).orElseThrow(() -> ApiException.badRequest("Unknown user " + id));
        if (user.getRole() != expected || !user.canSignIn()) {
            throw ApiException.badRequest(user.getName() + " cannot be assigned as " + expected);
        }
        return user;
    }

    private void notifyAssignees(Jira j, User actor, String message) {
        notifications.notifyJiraTeam(j, actor, "ASSIGNED", message, false);
    }

    private void reassign(Jira j, User actor, String field, User oldUser, User newUser, Consumer<User> setter) {
        Long oldId = oldUser == null ? null : oldUser.getId();
        Long newId = newUser == null ? null : newUser.getId();
        if (Objects.equals(oldId, newId)) {
            return;
        }
        setter.accept(newUser);
        audit.record(j, actor, "ASSIGNED", field, oldUser == null ? null : oldUser.getName(),
                newUser == null ? null : newUser.getName());
        if (newUser != null) {
            notifications.notify(newUser, j.getJiraKey(), "ASSIGNED", "You were assigned to " + j.getJiraKey() + ": " + j.getTitle());
        }
    }

    private <T> void apply(Jira j, User actor, String field, T oldValue, T newValue, Consumer<T> setter) {
        audit.change(j, actor, "UPDATED", field, oldValue, newValue, setter);
    }

    private static Map<Long, Long> toMap(List<Object[]> rows) {
        Map<Long, Long> map = new HashMap<>();
        for (Object[] row : rows) {
            map.put((Long) row[0], (Long) row[1]);
        }
        return map;
    }
}
