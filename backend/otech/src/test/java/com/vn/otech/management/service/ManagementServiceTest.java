package com.vn.otech.management.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.vn.otech.auth.repository.RoleRepository;
import com.vn.otech.auth.repository.UserRepository;
import com.vn.otech.entity.AccountStatus;
import com.vn.otech.entity.Role;
import com.vn.otech.entity.RoleName;
import com.vn.otech.entity.User;
import com.vn.otech.management.dto.CreateManagerRequest;
import com.vn.otech.management.repository.GroupManagementRepository;
import com.vn.otech.management.repository.ReportManagementRepository;
import com.vn.otech.market.repository.ProductRepository;
import com.vn.otech.post.repository.PostRepository;
import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ManagementServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private ProductRepository productRepository;
    @Mock private PostRepository postRepository;
    @Mock private GroupManagementRepository groupRepository;
    @Mock private ReportManagementRepository reportRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @InjectMocks private ManagementService managementService;

    @Test
    void managerCannotCreateAnotherManager() {
        User actor = user(RoleName.MANAGER);
        when(userRepository.findByEmailIgnoreCase("manager@example.com")).thenReturn(Optional.of(actor));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.createManager(
                        new CreateManagerRequest("New Manager", "new@example.com", "password123"),
                        "manager@example.com"));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(roleRepository, never()).findByName(RoleName.MANAGER);
    }

    @Test
    void adminCreatesVerifiedManagerWithEncodedPassword() {
        User actor = user(RoleName.ADMIN);
        Role managerRole = new Role();
        managerRole.setName(RoleName.MANAGER);
        when(userRepository.findByEmailIgnoreCase("admin@example.com")).thenReturn(Optional.of(actor));
        when(userRepository.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(roleRepository.findByName(RoleName.MANAGER)).thenReturn(Optional.of(managerRole));
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = managementService.createManager(
                new CreateManagerRequest("New Manager", "new@example.com", "password123"),
                "admin@example.com");

        assertEquals(RoleName.MANAGER, result.role());
        assertEquals(AccountStatus.ACTIVE, result.status());
        assertEquals("new@example.com", result.email());
        ArgumentCaptor<User> managerCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(managerCaptor.capture());
        assertTrue(managerCaptor.getValue().isEmailVerified());
        assertEquals("encoded-password", managerCaptor.getValue().getPasswordHash());
    }

    @Test
    void adminCanPromoteUserToAdminWithoutChangingAccountCreationTime() {
        User actor = user(RoleName.ADMIN);
        actor.setCreatedAt(LocalDateTime.of(2024, 1, 1, 0, 0));
        User target = user(RoleName.USER);
        LocalDateTime createdAt = LocalDateTime.of(2025, 1, 1, 0, 0);
        target.setCreatedAt(createdAt);
        Role adminRole = role(RoleName.ADMIN);
        UUID userId = target.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = managementService.changeUserRole(userId, RoleName.ADMIN, actor.getEmail());

        assertEquals(RoleName.ADMIN, result.role());
        assertEquals(createdAt, target.getCreatedAt());
        verify(userRepository).save(target);
    }

    @Test
    void adminCanPromoteManagerToAdmin() {
        User actor = user(RoleName.ADMIN);
        actor.setCreatedAt(LocalDateTime.of(2024, 1, 1, 0, 0));
        User target = user(RoleName.MANAGER);
        target.setCreatedAt(LocalDateTime.of(2025, 1, 1, 0, 0));
        Role adminRole = role(RoleName.ADMIN);
        UUID userId = target.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = managementService.changeUserRole(userId, RoleName.ADMIN, actor.getEmail());

        assertEquals(RoleName.ADMIN, result.role());
        verify(userRepository).save(target);
    }

    @Test
    void managerCannotChangeAnotherUsersRole() {
        User actor = user(RoleName.MANAGER);
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(role(RoleName.ADMIN)));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.changeUserRole(UUID.randomUUID(), RoleName.ADMIN, actor.getEmail()));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void earlierAdminCanRevokeLaterAdminsRole() {
        User actor = user(RoleName.ADMIN);
        actor.setCreatedAt(LocalDateTime.of(2025, 1, 1, 0, 0));
        User target = user(RoleName.ADMIN);
        target.setCreatedAt(LocalDateTime.of(2025, 1, 2, 0, 0));
        Role adminRole = role(RoleName.ADMIN);
        Role userRole = role(RoleName.USER);
        UUID userId = target.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(adminRole));
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = managementService.changeUserRole(userId, RoleName.USER, actor.getEmail());

        assertEquals(RoleName.USER, result.role());
        verify(userRepository).save(target);
    }

    @Test
    void laterAdminCannotRevokeEarlierAdminsRole() {
        User actor = user(RoleName.ADMIN);
        actor.setCreatedAt(LocalDateTime.of(2025, 1, 2, 0, 0));
        User target = user(RoleName.ADMIN);
        target.setCreatedAt(LocalDateTime.of(2025, 1, 1, 0, 0));
        UUID userId = target.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(role(RoleName.ADMIN)));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.changeUserRole(userId, RoleName.USER, actor.getEmail()));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void adminCannotManageAnotherAdminWithTheSameAccountCreationTime() {
        LocalDateTime createdAt = LocalDateTime.of(2025, 1, 1, 0, 0);
        User actor = user(RoleName.ADMIN);
        actor.setCreatedAt(createdAt);
        User target = user(RoleName.ADMIN);
        target.setCreatedAt(createdAt);
        UUID userId = target.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(role(RoleName.ADMIN)));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.changeUserRole(userId, RoleName.USER, actor.getEmail()));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void adminCanRevokeTheirOwnRoleWhenAnotherActiveAdminExists() {
        User actor = user(RoleName.ADMIN);
        Role userRole = role(RoleName.USER);
        UUID userId = actor.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(role(RoleName.ADMIN)));
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(userRole));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(actor));
        when(userRepository.countByRole_NameAndStatus(RoleName.ADMIN, AccountStatus.ACTIVE)).thenReturn(2L);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = managementService.changeUserRole(userId, RoleName.USER, actor.getEmail());

        assertEquals(RoleName.USER, result.role());
        verify(userRepository).save(actor);
    }

    @Test
    void lastActiveAdminCannotRevokeTheirOwnRole() {
        User actor = user(RoleName.ADMIN);
        UUID userId = actor.getId();
        when(roleRepository.findByNameForUpdate(RoleName.ADMIN)).thenReturn(Optional.of(role(RoleName.ADMIN)));
        when(userRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(userRepository.findById(userId)).thenReturn(Optional.of(actor));
        when(userRepository.countByRole_NameAndStatus(RoleName.ADMIN, AccountStatus.ACTIVE)).thenReturn(1L);

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.changeUserRole(userId, RoleName.USER, actor.getEmail()));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void managerCannotLockAnotherManagementAccount() {
        User manager = user(RoleName.MANAGER);
        UUID managerId = UUID.randomUUID();
        when(userRepository.findById(managerId)).thenReturn(Optional.of(manager));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.updateUserStatus(managerId, AccountStatus.LOCKED));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void deletedUserCannotBeReactivatedThroughStatusEndpoint() {
        User deletedUser = user(RoleName.USER);
        deletedUser.setStatus(AccountStatus.DELETED);
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.of(deletedUser));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.updateUserStatus(userId, AccountStatus.ACTIVE));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void managerCanResetUserPasswordAndOnlyEncodedPasswordIsPersisted() {
        User target = user(RoleName.USER);
        UUID userId = target.getId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(target));
        when(passwordEncoder.encode("NewPassword1!")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        managementService.resetUserPassword(userId, "NewPassword1!");

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("encoded-password", userCaptor.getValue().getPasswordHash());
        assertEquals(AccountStatus.ACTIVE, userCaptor.getValue().getStatus());
        verify(passwordEncoder).encode("NewPassword1!");
    }

    @Test
    void cannotResetPasswordForMissingUser() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.resetUserPassword(userId, "NewPassword1!"));

        assertEquals(HttpStatus.NOT_FOUND, exception.getStatusCode());
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void cannotResetPasswordForManagementAccount() {
        User manager = user(RoleName.MANAGER);
        UUID userId = manager.getId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(manager));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.resetUserPassword(userId, "NewPassword1!"));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatusCode());
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void cannotResetPasswordForDeletedUser() {
        User deletedUser = user(RoleName.USER);
        deletedUser.setStatus(AccountStatus.DELETED);
        UUID userId = deletedUser.getId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(deletedUser));

        ResponseStatusException exception = assertThrows(ResponseStatusException.class,
                () -> managementService.resetUserPassword(userId, "NewPassword1!"));

        assertEquals(HttpStatus.CONFLICT, exception.getStatusCode());
        verify(passwordEncoder, never()).encode(any());
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void resettingLockedUserPasswordDoesNotUnlockAccount() {
        User lockedUser = user(RoleName.USER);
        lockedUser.setStatus(AccountStatus.LOCKED);
        UUID userId = lockedUser.getId();
        when(userRepository.findById(userId)).thenReturn(Optional.of(lockedUser));
        when(passwordEncoder.encode("NewPassword1!")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        managementService.resetUserPassword(userId, "NewPassword1!");

        assertEquals(AccountStatus.LOCKED, lockedUser.getStatus());
        assertEquals("encoded-password", lockedUser.getPasswordHash());
    }

    private User user(RoleName roleName) {
        Role role = role(roleName);
        User user = new User();
        user.setId(UUID.randomUUID());
        user.setFullName("Test account");
        user.setEmail(roleName.name().toLowerCase() + "@example.com");
        user.setRole(role);
        user.setStatus(AccountStatus.ACTIVE);
        return user;
    }

    private Role role(RoleName roleName) {
        Role role = new Role();
        role.setName(roleName);
        return role;
    }
}
