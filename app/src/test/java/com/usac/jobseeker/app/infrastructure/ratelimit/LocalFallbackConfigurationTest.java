package com.usac.jobseeker.app.infrastructure.ratelimit;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.MutablePropertySources;
import org.springframework.core.io.ClassPathResource;

/**
 * TD-068: el `application.yml` real enlaza el interruptor del respaldo local, y solo en lo que
 * cuesta dinero o CPU. Se enlaza sin levantar un contexto de Spring (cada uno cuesta segundos).
 */
class LocalFallbackConfigurationTest {

  @Test
  void onlyTheCostlyPoliciesKeepALocalLimitWhenRedisFails() throws Exception {
    MutablePropertySources sources = new MutablePropertySources();
    List<org.springframework.core.env.PropertySource<?>> loaded =
        new YamlPropertySourceLoader()
            .load("application", new ClassPathResource("application.yml"));
    loaded.forEach(sources::addLast);
    assertThat(sources).isNotEmpty();

    RateLimitProperties properties =
        new Binder(ConfigurationPropertySources.from(sources))
            .bind("jobseeker.ratelimit", RateLimitProperties.class)
            .get();

    Set<String> guarded =
        properties.policies().entrySet().stream()
            .filter(e -> e.getValue().localFallback())
            .map(java.util.Map.Entry::getKey)
            .collect(java.util.stream.Collectors.toSet());
    assertThat(guarded)
        .containsExactlyInAnyOrder(
            "login", "upload", "search", "export", "suggestions", "report", "generate");
  }

  @Test
  void aPolicyWithoutTheSwitchLetsRequestsThrough() {
    MutablePropertySources sources = new MutablePropertySources();
    sources.addFirst(
        new MapPropertySource(
            "p",
            java.util.Map.of(
                "x.policies.read.capacity", "5",
                "x.policies.read.refill-tokens", "5",
                "x.policies.read.refill-period", "1m",
                "x.policies.read.key", "ACCOUNT")));

    var bound =
        new Binder(ConfigurationPropertySources.from(sources))
            .bind(
                "x.policies",
                org.springframework.boot.context.properties.bind.Bindable.mapOf(
                    String.class, RateLimitProperties.Policy.class))
            .get();

    assertThat(bound.get("read").localFallback()).isFalse();
  }
}
