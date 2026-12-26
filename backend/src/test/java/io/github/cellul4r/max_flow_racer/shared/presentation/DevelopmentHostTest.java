package io.github.cellul4r.max_flow_racer.shared.presentation;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalLong;
import java.util.Set;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.PropertiesLoaderUtils;

class DevelopmentHostTest {
    private final DevelopmentHost on = new DevelopmentHost(true);

    @Test
    void theHeaderNamesTheAccount() {
        assertEquals(OptionalLong.of(1), on.accountFrom("1"));
        assertEquals(OptionalLong.of(990_001), on.accountFrom(" 990001 "));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"abc", "0", "-1", "1.5", "1, 2", "9223372036854775808"})
    void anythingElseNamesNobody(String header) {
        assertEquals(OptionalLong.empty(), on.accountFrom(header));
    }

    @Test
    void switchedOffTheHeaderDoesNothing() {
        assertEquals(OptionalLong.empty(), new DevelopmentHost(false).accountFrom("1"));
    }

    /** With any other settings, also ones that are added later, a server doesn't know the shortcut. */
    @Test
    void onlyTheDevelopmentSettingsSwitchItOn() throws Exception {
        Set<String> on = new TreeSet<>();
        for (Resource settings : new PathMatchingResourcePatternResolver()
                .getResources("classpath*:application*.properties")) {
            if ("true".equals(PropertiesLoaderUtils.loadProperties(settings)
                    .getProperty("max-flow-racer.development-host.enabled"))) {
                on.add(settings.getFilename());
            }
        }

        assertEquals(Set.of("application-dev.properties"), on);
    }
}
