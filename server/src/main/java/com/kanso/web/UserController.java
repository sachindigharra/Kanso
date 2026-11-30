package com.kanso.web;

import com.kanso.dto.Requests.CreateProject;
import com.kanso.dto.Requests.CreateUser;
import com.kanso.dto.Requests.UpdateUser;
import com.kanso.dto.Views.ProjectView;
import com.kanso.dto.Views.UserView;
import com.kanso.security.CurrentUser;
import com.kanso.domain.Role;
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

    /** Everyone sees active users (for assignment pickers); only admins may list inactive ones too. */
    @GetMapping("/users")
    public List<UserView> users(@RequestParam(defaultValue = "false") boolean includeInactive) {
        boolean admin = currentUser.get().getRole() == Role.ADMIN;
        return userService.list(includeInactive && admin);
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
