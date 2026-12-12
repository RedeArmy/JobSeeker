package com.usac.jobseeker.common.application.features;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class FeatureFlagsTest {

  private static final Pattern KEBAB = Pattern.compile("[a-z]+(-[a-z]+)*");

  @Test
  void everyFlagIsListedWithADescriptionAndAKebabCaseName() {
    assertThat(FeatureFlags.CATALOG).hasSize(8);
    assertThat(FeatureFlags.CATALOG)
        .containsKey(FeatureFlags.RECRUITER_EMAIL_VERIFICATION)
        .containsKey(FeatureFlags.CV_GENERATOR)
        .containsKey(FeatureFlags.RECRUITER_PUBLIC_PROFILE);
    FeatureFlags.CATALOG.forEach(
        (name, description) -> {
          assertThat(name).matches(KEBAB);
          assertThat(description).isNotBlank();
        });
  }
}
