package io.github.cellul4r.max_flow_racer.gameconfiguration.presentation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/**
 * A full replacement of a configuration's editable settings under optimistic
 * concurrency: {@code expectedRevision} is the revision the client last read.
 * Only presence is checked here; the use case rejects negative or stale
 * revisions and enforces the configuration rules.
 */
public record UpdateGameConfigurationRequest(
        @NotNull Long expectedRevision,
        @NotNull @Valid GameConfigurationRequest configuration) {
}
