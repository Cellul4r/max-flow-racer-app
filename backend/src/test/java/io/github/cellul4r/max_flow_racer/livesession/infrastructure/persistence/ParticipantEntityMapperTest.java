package io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.persistence.entity.ParticipantEntity;

class ParticipantEntityMapperTest {
    private static final Instant JOINED = Instant.parse("2026-12-03T10:15:30Z");
    private static final SeatTokenDigest DIGEST = new SeatTokenDigest("ab".repeat(32));
    private final NewParticipant seat = new NewParticipant(new Nickname("Alex"), Avatar.HEXAGON, DIGEST, JOINED);

    @Test
    void aNewSeatBecomesAnActiveRowInItsSession() {
        ParticipantEntity entity = ParticipantEntityMapper.toEntity(seat, 5);

        assertEquals(5, entity.getSessionId());
        assertEquals("Alex", entity.getNickname());
        assertEquals(Avatar.HEXAGON, entity.getAvatar());
        assertEquals("ab".repeat(32), entity.getSeatTokenDigest());
        assertEquals(JOINED, entity.getJoinedAt());
        assertNull(entity.getRemovedAt());
    }

    @Test
    void aSavedRowComesBackAsTheSameSeatWithItsIds() {
        ParticipantEntity entity = ParticipantEntityMapper.toEntity(seat, 5);
        ReflectionTestUtils.setField(entity, "id", 7L);

        assertEquals(seat.withIds(7, 5), ParticipantEntityMapper.toDomain(entity));
    }

    /** A row is never trimmed or fixed on the way out: a nickname the domain refuses fails loudly. */
    @Test
    void aRowWithANicknameTheDomainRefusesFailsLoudly() {
        var entity = new ParticipantEntity(5, " Alex", Avatar.STAR, "ab".repeat(32), JOINED);
        ReflectionTestUtils.setField(entity, "id", 7L);

        assertThrows(IllegalArgumentException.class, () -> ParticipantEntityMapper.toDomain(entity));
    }
}
