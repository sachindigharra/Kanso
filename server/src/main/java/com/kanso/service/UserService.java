package com.kanso.service;

import com.kanso.domain.Project;
import com.kanso.domain.User;
import com.kanso.dto.Requests.CreateProject;
import com.kanso.dto.Requests.CreateUser;
import com.kanso.dto.Requests.UpdateUser;
import com.kanso.dto.Views.ProjectView;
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
    private final CurrentUser currentUser;

    @Transactional(readOnly = true)
    public List<UserView> list(boolean includeInactive) {
        List<User> found = includeInactive ? users.findAll(Sort.by("name")) : users.findByActiveTrueOrderByNameAsc();
        return found.stream().map(UserView::of).toList();
    }

    public UserView create(CreateUser req) {
        if (users.existsByEmailIgnoreCase(req.email())) {
            throw ApiException.conflict("A user with this e-mail already exists");
        }
        User user = new User();
        user.setName(req.name());
        user.setEmail(req.email().trim().toLowerCase());
        user.setPasswordHash(passwordEncoder.encode(req.password()));
        user.setRole(req.role());
        users.save(user);
        audit.record(null, currentUser.get(), "USER_CREATED", "user", null, user.getEmail() + " (" + user.getRole() + ")");
        return UserView.of(user);
    }

    public UserView update(Long id, UpdateUser req) {
        User actor = currentUser.get();
        User user = users.findById(id).orElseThrow(() -> ApiException.notFound("User"));
        if (user.getId().equals(actor.getId()) && (Boolean.FALSE.equals(req.active())
                || (req.role() != null && req.role() != user.getRole()))) {
            throw ApiException.badRequest("You cannot deactivate yourself or change your own role");
        }
        if (req.name() != null && !req.name().isBlank()) user.setName(req.name());
        if (req.role() != null) user.setRole(req.role());
        if (req.active() != null) user.setActive(req.active());
        if (req.password() != null) user.setPasswordHash(passwordEncoder.encode(req.password()));
        audit.record(null, actor, "USER_UPDATED", "user", null, user.getEmail());
        return UserView.of(user);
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
}
