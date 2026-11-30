package com.kanso.web;

import com.kanso.domain.Role;
import com.kanso.dto.Requests.CreateProject;
import com.kanso.dto.Requests.CreateUser;
import com.kanso.dto.Requests.UpdateUser;
import com.kanso.dto.Views.ProjectView;
import com.kanso.dto.Views.UserCounts;
import com.kanso.dto.Views.UserView;
import com.kanso.security.CurrentUser;
import com.kanso.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final CurrentUser currentUser;

    /** Everyone sees users who can sign in (for assignment pickers); admins can also list pending and inactive ones. */
    @GetMapping("/users")
    public List<UserView> users(@RequestParam(defaultValue = "false") boolean includeInactive) {
        boolean admin = currentUser.get().getRole() == Role.ADMIN;
        return userService.list(includeInactive && admin);
    }

    @GetMapping("/users/counts")
    @PreAuthorize("hasRole('ADMIN')")
    public UserCounts counts() {
        return userService.counts();
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UserView create(@Valid @RequestBody CreateUser req) {
        return userService.create(req);
    }

    @PutMapping("/users/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UserView update(@PathVariable Long id, @Valid @RequestBody UpdateUser req) {
        return userService.update(id, req);
    }

    /** Rejects (deletes) a pending registration. */
    @DeleteMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void reject(@PathVariable Long id) {
        userService.reject(id);
    }

    @GetMapping("/projects")
    public List<ProjectView> projects() {
        return userService.listProjects();
    }

    @PostMapping("/projects")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ProjectView createProject(@Valid @RequestBody CreateProject req) {
        return userService.createProject(req);
    }
}
