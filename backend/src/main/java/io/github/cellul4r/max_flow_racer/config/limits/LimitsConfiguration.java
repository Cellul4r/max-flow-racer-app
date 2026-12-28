package io.github.cellul4r.max_flow_racer.config.limits;

import java.util.Map;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

import io.github.bucket4j.TimeMeter;
import io.github.cellul4r.max_flow_racer.account.infrastructure.email.SiteAddress;
import tools.jackson.databind.json.JsonMapper;

/** The limits from the settings (SEC-4). {@code SecurityConfiguration} puts them in front of the controllers. */
@Configuration
public class LimitsConfiguration {
    /** How many buckets are kept: far more than we ever have in two hours, and still a small part of the memory. */
    private static final Map<CountedFor, Integer> MOST_COUNTERS =
            Map.of(CountedFor.ADDRESS, 100_000, CountedFor.PLAYER, 10_000, CountedFor.HOST, 10_000);

    @Bean
    Limits limits(@Value("${max-flow-racer.limits.players-per-address}") int playersPerAddress,
            @Value("${max-flow-racer.site-url}") String siteUrl, JsonMapper json) {
        return new Limits(playersPerAddress, new SiteAddress(siteUrl).value(), json);
    }

    /** Also while the limits are off, because the description is about a real server. */
    @Bean
    OpenApiCustomizer limitsInTheApiDescription(Limits limits) {
        return new LimitsInTheApiDescription(limits);
    }

    @Bean
    RequestLimits requestLimits(Limits limits, @Value("${max-flow-racer.limits.enabled}") boolean enabled) {
        return enabled ? RequestLimits.with(limits, new Counters(MOST_COUNTERS, TimeMeter.SYSTEM_NANOTIME))
                : RequestLimits.off();
    }

    /**
     * In front of everything, also of Spring Security, because Spring reads a
     * form that comes with PUT before that. It counts nobody, so it is always on.
     */
    @Bean
    FilterRegistrationBean<TooLargeRequestsFilter> tooLargeRequestsFilter(JsonMapper json) {
        var filter = new FilterRegistrationBean<>(new TooLargeRequestsFilter(json));
        filter.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return filter;
    }
}
