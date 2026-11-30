package com.kanso.service;

import com.kanso.config.KansoProperties;
import com.kanso.domain.Project;
import com.kanso.domain.Role;
import com.kanso.domain.User;
import com.kanso.domain.UserStatus;
import com.kanso.dto.Requests.CreateProject;
import com.kanso.dto.Requests.CreateUser;
import com.kanso.dto.Requests.Register;
import com.kanso.dto.Requests.UpdateUser;
import com.kanso.dto.Views.ProjectView;
import com.kanso.dto.Views.RegistrationResult;
import com.kanso.dto.Views.UserCounts;
import com.kanso.dto.Views.UserView;
import com.kanso.repository.ProjectRepository;
import com.kanso.repository.UserRepository;
import com.kanso.security.CurrentUser;
import com.kanso.web.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class UserService {

    private final UserRepository users;
    private final ProjectRepository projects;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final NotificationService notifications;
    private final CurrentUser currentUser;
    private final KansoProperties properties;

    /** Only users who can sign in unless includeAll is set (admin user management). */
    @Transactional(readOnly = true)
    public List<UserView> list(boolean includeAll) {
        List<User> found = includeAll ? users.findAll(Sort.by("name")) : users.findByActiveTrueAndApprovedTrueOrderByNameAsc();
        return found.stream().map(UserView::of).toList();
    }

    @Transactional(readOnly = true)
    public UserCounts counts() {
        return new UserCounts(users.countByApprovedFalse(), users.countByApprovedTrueAndActiveTrue(),
                users.countByApprovedTrueAndActiveFalse());
    }

    /** Admin-created accounts are approved immediately and may start with any role. */
    public UserView create(CreateUser req) {
        if (users.existsByEmailIgnoreCase(req.email().trim())) {
            throw ApiException.conflict("A user with this e-mail already exists");
        }
        User user = new User();
        user.setName(req.name().trim());
        user.setEmail(normalise(req.email()));
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        users.save(user);
        audit.record(null, currentUser.get(), "USER_CREATED", user.getEmail(), null, user.getRole());
        return UserView.of(user);
    }

    /** Public sign-up. The role is always Viewer; the account stays pending until approved when approval is required. */
    public RegistrationResult register(Register req) {
        KansoProperties.Registration settings = properties.registration();
        if (!settings.enabled()) {
            throw ApiException.forbidden("Self-registration is disabled. Ask an administrator to create your account.");
        }
        String email = normalise(req.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("An account with this e-mail already exists");
        }
        User user = new User();
        user.setName(req.name().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(Role.VIEWER);
        user.setApproved(!settings.requireApproval());
        users.save(user);
        audit.record(null, user, "USER_REGISTERED", user.getEmail(), null, user.status());
        if (!user.isApproved()) {
            users.findActiveByRole(Role.ADMIN).forEach(admin -> notifications.notify(admin, null, "USER_REGISTRATION",
                    user.getName() + " (" + user.getEmail() + ") is waiting for account approval"));
        }
        String message = user.isApproved()
                ? "Account created. You can sign in now with read-only (Viewer) access."
                : "Registration received. An administrator must approve your account before you can sign in. "
                        + "You will start with read-only (Viewer) access.";
        return new RegistrationResult(user.status(), message);
    }

    public UserView update(Long id, UpdateUser req) {
        User actor = currentUser.get();
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        boolean changesRole = req.role() != null && req.role() != user.getRole();
        boolean leavesActive = req.status() != null && req.status() != UserStatus.ACTIVE;
        if (user.getId().equals(actor.getId()) && (changesRole || leavesActive)) {
            throw ApiException.badRequest("You cannot deactivate yourself or change your own role");
        }
        if (req.status() == UserStatus.PENDING) {
            throw ApiException.badRequest("A user cannot be moved back to pending");
        }
        if (req.status() == UserStatus.INACTIVE && !user.isApproved()) {
            throw ApiException.badRequest("Reject the pending registration instead of deactivating it");
        }

        if (req.name() != null && !req.name().isBlank()) {
            user.setName(req.name().trim());
        }
        if (changesRole) {
            audit.record(null, actor, "USER_ROLE_CHANGED", user.getEmail(), user.getRole(), req.role());
            user.setRole(req.role());
        }
        if (req.status() == UserStatus.ACTIVE) {
            if (!user.isApproved()) {
                user.setApproved(true);
                user.setActive(true);
                audit.record(null, actor, "USER_APPROVED", user.getEmail(), UserStatus.PENDING, UserStatus.ACTIVE);
            } else if (!user.isActive()) {
                user.setActive(true);
                audit.record(null, actor, "USER_ACTIVATED", user.getEmail(), UserStatus.INACTIVE, UserStatus.ACTIVE);
            }
        } else if (req.status() == UserStatus.INACTIVE && user.isActive()) {
            user.setActive(false);
            audit.record(null, actor, "USER_DEACTIVATED", user.getEmail(), UserStatus.ACTIVE, UserStatus.INACTIVE);
        }
        if (req.password() != null) {
            user.setPasswordHash(passwordEncoder.encode(req.password()));
            audit.record(null, actor, "USER_PASSWORD_RESET", user.getEmail(), null, null);
        }
        return UserView.of(user);
    }

    /** Declines a pending registration by deleting it. Approved users are deactivated instead, never deleted. */
    public void reject(Long id) {
        User actor = currentUser.get();
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (user.isApproved()) {
            throw ApiException.badRequest("Only pending registrations can be rejected. Deactivate the user instead.");
        }
        users.delete(user);
        audit.record(null, actor, "USER_REJECTED", user.getEmail(), UserStatus.PENDING, null);
    }

    @Transactional(readOnly = true)
    public List<ProjectView> listProjects() {
        return projects.findAll(Sort.by("name")).stream().map(ProjectView::of).toList();
    }

    public ProjectView createProject(CreateProject req) {
        if (projects.existsByNameIgnoreCase(req.name())) {
            throw ApiException.conflict("A project with this name already exists");
        }
        Project project = new Project();
        project.setName(req.name());
        project.setDescription(req.description());
        return ProjectView.of(projects.save(project));
    }

    private static String normalise(String email) {
        return email.trim().toLowerCase();
    }
}
