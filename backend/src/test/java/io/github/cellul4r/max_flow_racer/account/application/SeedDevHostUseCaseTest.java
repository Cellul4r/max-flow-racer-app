package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.gateway.DevHostAccountGateway;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Email;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

class SeedDevHostUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-27T09:00:00Z");
    private final PasswordHasher hasher = mock(PasswordHasher.class);
    private final DevHostAccountGateway gateway = mock(DevHostAccountGateway.class);
    private final SeedDevHostUseCase useCase = new SeedDevHostUseCase(hasher, gateway, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void doesNothingWhenBothSettingsAreBlank() {
        useCase.execute("", "   ");
        useCase.execute(null, null);

        verifyNoInteractions(hasher, gateway);
    }

    @Test
    void requiresBothEmailAndPassword() {
        assertThrows(IllegalStateException.class, () -> useCase.execute("host@school.com", ""));
        assertThrows(IllegalStateException.class, () -> useCase.execute("   ", "blue-river7"));
        verifyNoInteractions(hasher, gateway);
    }

    @Test
    void rejectsInvalidEmailOrWeakPassword() {
        assertThrows(IllegalStateException.class, () -> useCase.execute("not-an-email", "blue-river7"));
        assertThrows(IllegalStateException.class, () -> useCase.execute("host@school.com", "weak"));
        verifyNoInteractions(hasher, gateway);
    }

    @Test
    void hashesPasswordAndUpsertsAccountOne() {
        var hash = new PasswordHash("$argon2id$stub");
        when(hasher.hash(Password.of("blue-river7"))).thenReturn(hash);

        useCase.execute(" Host@School.com ", "blue-river7");

        verify(gateway).upsertHostOne(Email.of("host@school.com"), hash, NOW);
    }

    @Test
    void requiresAllDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new SeedDevHostUseCase(null, gateway, Clock.systemUTC()));
        assertThrows(IllegalArgumentException.class, () -> new SeedDevHostUseCase(hasher, null, Clock.systemUTC()));
        assertThrows(IllegalArgumentException.class, () -> new SeedDevHostUseCase(hasher, gateway, null));
        assertEquals(NOW, Clock.fixed(NOW, ZoneOffset.UTC).instant());
    }
}
