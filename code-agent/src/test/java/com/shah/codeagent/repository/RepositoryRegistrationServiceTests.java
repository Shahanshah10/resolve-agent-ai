package com.shah.codeagent.repository;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import com.shah.codeagent.repository.api.RegisterRepositoryRequest;
import com.shah.codeagent.repository.domain.RepositoryRegistration;
import com.shah.codeagent.repository.github.GitHubClient;
import com.shah.codeagent.repository.persistence.RepositoryRegistrationRepository;
import com.shah.codeagent.repository.service.RepositoryRegistrationService;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RepositoryRegistrationServiceTests {
    @Test
    void registersOnlyAfterMockGitHubConfirmsPermissions() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl("https://github.com/acme/payments")).thenReturn(Optional.empty());
        when(github.getRepository("Acme", "Payments")).thenReturn(new GitHubClient.RepositoryMetadata("Acme", "Payments", "main", true, true));
        when(store.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var service = new RepositoryRegistrationService(store, github);
        RepositoryRegistration saved = service.register(new RegisterRepositoryRequest("https://github.com/Acme/Payments", "0 0 2 * * *", true));
        assertEquals("https://github.com/acme/payments", saved.getCanonicalUrl());
        assertEquals("main", saved.getDefaultBranch());
        assertTrue(saved.isActive());
        verify(github).getRepository("Acme", "Payments");
    }

    @Test
    void rejectsRepositoriesWithoutPushPermission() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl(any())).thenReturn(Optional.empty());
        when(github.getRepository("acme", "private-repo")).thenReturn(new GitHubClient.RepositoryMetadata("acme", "private-repo", "main", true, false));
        var service = new RepositoryRegistrationService(store, github);
        assertThrows(RepositoryRegistrationService.RepositoryAccessException.class,
                () -> service.register(new RegisterRepositoryRequest("https://github.com/acme/private-repo.git", null, true)));
        verify(store, never()).save(any());
    }

    @Test
    void rejectsDuplicateCanonicalRepositoryBeforeCallingGitHub() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl("https://github.com/acme/repo"))
                .thenReturn(Optional.of(new RepositoryRegistration("url", "acme", "repo", "main",
                        true, null, java.time.Instant.now())));
        RepositoryRegistrationService service = new RepositoryRegistrationService(store, github);

        assertThrows(RepositoryRegistrationService.RepositoryConflictException.class,
                () -> service.register(new RegisterRepositoryRequest("https://github.com/acme/repo", null, true)));
        verifyNoInteractions(github);
        verify(store, never()).save(any());
    }

    @Test
    void rejectsInvalidCronBeforeVerifyingRepository() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl(anyString())).thenReturn(Optional.empty());
        RepositoryRegistrationService service = new RepositoryRegistrationService(store, github);

        assertThrows(IllegalArgumentException.class, () -> service.register(
                new RegisterRepositoryRequest("https://github.com/acme/repo", "invalid cron", true)));
        assertThrows(IllegalArgumentException.class, () -> service.register(
                new RegisterRepositoryRequest("https://github.com/acme/repo", "5 * * * * *", true)));
        verifyNoInteractions(github);
    }

    @Test
    void wrapsGitHubFailureAndRejectsUnreadableRepository() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl(anyString())).thenReturn(Optional.empty());
        doThrow(new IllegalStateException("private detail")).when(github).getRepository("acme", "repo");
        RepositoryRegistrationService service = new RepositoryRegistrationService(store, github);
        RepositoryRegistrationService.RepositoryAccessException unavailable = assertThrows(
                RepositoryRegistrationService.RepositoryAccessException.class,
                () -> service.register(new RegisterRepositoryRequest("https://github.com/acme/repo", null, true)));
        assertFalse(unavailable.getMessage().contains("private detail"));

        doReturn(new GitHubClient.RepositoryMetadata("acme", "repo", "main", false, true))
                .when(github).getRepository("acme", "repo");
        RepositoryRegistrationService.RepositoryAccessException forbidden = assertThrows(
                RepositoryRegistrationService.RepositoryAccessException.class,
                () -> service.register(new RegisterRepositoryRequest("https://github.com/acme/repo", null, true)));
        assertTrue(forbidden.getMessage().contains("read access"));
        verify(store, never()).save(any());
    }

    @Test
    void defaultsActiveStateAndNormalizesBlankSchedule() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl(anyString())).thenReturn(Optional.empty());
        when(github.getRepository("acme", "repo"))
                .thenReturn(new GitHubClient.RepositoryMetadata("acme", "repo", "main", true, true));
        when(store.save(any())).thenAnswer(inv -> inv.getArgument(0));
        RepositoryRegistration saved = new RepositoryRegistrationService(store, github).register(
                new RegisterRepositoryRequest("https://github.com/acme/repo", "  ", null));

        assertTrue(saved.isActive());
        assertNull(saved.getScanScheduleCron());
    }

    @Test
    void mapsSaveRaceToRepositoryConflict() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        GitHubClient github = mock(GitHubClient.class);
        when(store.findByCanonicalUrl(anyString())).thenReturn(Optional.empty());
        when(github.getRepository("acme", "repo"))
                .thenReturn(new GitHubClient.RepositoryMetadata("acme", "repo", "main", true, true));
        when(store.save(any())).thenThrow(new DuplicateKeyException("concurrent insert"));

        assertThrows(RepositoryRegistrationService.RepositoryConflictException.class,
                () -> new RepositoryRegistrationService(store, github).register(
                        new RegisterRepositoryRequest("https://github.com/acme/repo", null, true)));
    }

    @Test
    void listsGetsAndDeactivatesRepositories() {
        RepositoryRegistrationRepository store = mock(RepositoryRegistrationRepository.class);
        RepositoryRegistration active = new RepositoryRegistration("url", "acme", "repo", "main",
                true, null, java.time.Instant.now());
        when(store.findAll()).thenReturn(java.util.List.of(active));
        when(store.findById("repo")).thenReturn(Optional.of(active));
        when(store.save(any())).thenAnswer(inv -> inv.getArgument(0));
        RepositoryRegistrationService service = new RepositoryRegistrationService(store, mock(GitHubClient.class));

        assertEquals(java.util.List.of(active), service.list());
        assertSame(active, service.get("repo"));
        service.delete("repo");
        assertFalse(active.isActive());
        verify(store).save(active);

        when(store.findById("missing")).thenReturn(Optional.empty());
        assertThrows(RepositoryRegistrationService.RepositoryNotFoundException.class,
                () -> service.get("missing"));
        assertThrows(RepositoryRegistrationService.RepositoryNotFoundException.class,
                () -> service.delete("missing"));
    }
}
