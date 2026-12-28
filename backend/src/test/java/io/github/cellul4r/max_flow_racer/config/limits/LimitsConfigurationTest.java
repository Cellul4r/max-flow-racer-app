package io.github.cellul4r.max_flow_racer.config.limits;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import tools.jackson.databind.json.JsonMapper;

/** Reads the real settings files, so it shows which limits a server has. */
class LimitsConfigurationTest {
    private final ApplicationContextRunner server = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(LimitsConfiguration.class)
            .withBean(JsonMapper.class, JsonMapper::new)
            .withPropertyValues("SITE_URL=https://race.example.com");

    /** So nobody has to think of it on a real server. Only the automatic tests switch them off. */
    @ParameterizedTest
    @CsvSource({"'', true", "dev, true", "test, false"})
    void theLimitsAreOnUnlessSomebodySwitchesThemOff(String profile, boolean on) {
        server.withPropertyValues("spring.profiles.active=" + profile)
                .run(context -> assertEquals(on, context.getBean(RequestLimits.class).isOn()));
    }

    @ParameterizedTest
    @CsvSource({"'', 125", "PLAYERS_PER_ADDRESS=500, 500"})
    void aServerCanHaveMorePlayersBehindOneAddress(String setting, int wrongPins) {
        server.withPropertyValues(setting).run(context -> {
            List<Rule> rules = context.getBean(Limits.class)
                    .about(new MockHttpServletRequest("GET", "/api/join-codes/042719"));
            assertEquals(wrongPins, rules.getFirst().limit().atOnce());
        });
    }

    @ParameterizedTest
    @CsvSource({"https://race.example.com", "https://race.example.com/"})
    void theWayBackFromGoogleLeadsToOurSite(String site) {
        server.withPropertyValues("SITE_URL=" + site).run(context -> {
            var answer = new MockHttpServletResponse();
            Rule google = context.getBean(Limits.class)
                    .about(new MockHttpServletRequest("GET", "/api/login/google")).getFirst();
            google.tooOften().answer(answer, google.limit().every());
            assertEquals("https://race.example.com/login?google=try-later", answer.getRedirectedUrl());
        });
    }

    @Test
    void aServerThatWouldStopEveryoneDoesNotStart() {
        server.withPropertyValues("PLAYERS_PER_ADDRESS=0").run(context -> assertThat(context).hasFailed());
    }
}
