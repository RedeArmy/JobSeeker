package com.usac.jobseeker.matching.evaluation;

import com.usac.jobseeker.common.domain.model.AccountId;
import com.usac.jobseeker.matching.domain.model.CandidateProfileId;
import com.usac.jobseeker.matching.domain.model.CandidateSignals;
import com.usac.jobseeker.matching.domain.model.JobPostingId;
import com.usac.jobseeker.matching.domain.model.JobSignals;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** El conjunto dorado sintético de `evaluation/golden.json`. */
record GoldenSet(
    LocalDate today,
    Map<String, JobSignals> vacancies,
    Map<String, CandidateSignals> candidates,
    Map<String, Map<String, Integer>> grades) {

  int grade(String vacancy, String candidate) {
    return grades.getOrDefault(vacancy, Map.of()).getOrDefault(candidate, 0);
  }

  static JsonNode resource(String name) {
    try (InputStream in = GoldenSet.class.getResourceAsStream("/evaluation/" + name)) {
      return JsonMapper.builder()
          .build()
          .readTree(new String(in.readAllBytes(), StandardCharsets.UTF_8));
    } catch (IOException failure) {
      throw new UncheckedIOException(failure);
    }
  }

  static GoldenSet load() {
    JsonNode root = resource("golden.json");
    Map<String, JobSignals> vacancies = new LinkedHashMap<>();
    root.path("vacancies").forEach(v -> vacancies.put(text(v, "id"), vacancy(v)));
    Map<String, CandidateSignals> candidates = new LinkedHashMap<>();
    root.path("candidates").forEach(c -> candidates.put(text(c, "id"), candidate(c)));
    Map<String, Map<String, Integer>> grades = new LinkedHashMap<>();
    root.path("grades")
        .properties()
        .forEach(
            vacancy -> {
              Map<String, Integer> byCandidate = new LinkedHashMap<>();
              vacancy
                  .getValue()
                  .properties()
                  .forEach(e -> byCandidate.put(e.getKey(), e.getValue().asInt()));
              grades.put(vacancy.getKey(), byCandidate);
            });
    return new GoldenSet(LocalDate.parse(text(root, "today")), vacancies, candidates, grades);
  }

  private static JobSignals vacancy(JsonNode v) {
    List<JobSignals.Requirement> requirements = new ArrayList<>();
    v.path("requirements")
        .forEach(
            r ->
                requirements.add(
                    new JobSignals.Requirement(
                        text(r, "type"),
                        r.path("mandatory").asBoolean(),
                        text(r, "skillName"),
                        number(r, "minLevel"),
                        text(r, "educationLevel"),
                        number(r, "minYears"),
                        text(r, "language"),
                        text(r, "minProficiency"))));
    return new JobSignals(
        new JobPostingId(id(text(v, "id"))),
        1,
        true,
        false,
        "PUBLISHED",
        text(v, "title"),
        text(v, "description"),
        text(v, "modality"),
        text(v, "country"),
        number(v, "salaryMin") == null
            ? null
            : new JobSignals.Salary(
                BigDecimal.valueOf(number(v, "salaryMin")),
                BigDecimal.valueOf(number(v, "salaryMax")),
                "USD",
                "MONTH"),
        requirements);
  }

  private static CandidateSignals candidate(JsonNode c) {
    List<CandidateSignals.Experience> experiences = new ArrayList<>();
    c.path("experiences")
        .forEach(
            e ->
                experiences.add(
                    new CandidateSignals.Experience(
                        text(e, "title"),
                        date(e, "start"),
                        date(e, "end"),
                        text(e, "description"))));
    List<CandidateSignals.Education> education = new ArrayList<>();
    c.path("education")
        .forEach(
            e ->
                education.add(
                    new CandidateSignals.Education(
                        text(e, "degree"), text(e, "level"), date(e, "completed"))));
    List<CandidateSignals.Skill> skills = new ArrayList<>();
    c.path("skills")
        .forEach(s -> skills.add(new CandidateSignals.Skill(text(s, "name"), number(s, "level"))));
    List<CandidateSignals.Language> languages = new ArrayList<>();
    c.path("languages")
        .forEach(
            l ->
                languages.add(
                    new CandidateSignals.Language(text(l, "language"), text(l, "proficiency"))));
    return new CandidateSignals(
        new CandidateProfileId(id(text(c, "id"))),
        new AccountId(id("account-" + text(c, "id"))),
        true,
        text(c, "headline"),
        text(c, "country"),
        text(c, "modality"),
        "FULL_TIME",
        false,
        number(c, "salaryMin") == null
            ? null
            : new CandidateSignals.Salary(
                BigDecimal.valueOf(number(c, "salaryMin")), null, "USD", "MONTH"),
        experiences,
        education,
        List.of(),
        List.of(),
        skills,
        languages,
        List.of());
  }

  private static UUID id(String name) {
    return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
  }

  private static String text(JsonNode node, String field) {
    JsonNode value = node.path(field);
    return value.isMissingNode() || value.isNull() ? null : value.asString();
  }

  private static Integer number(JsonNode node, String field) {
    JsonNode value = node.path(field);
    return value.isMissingNode() || value.isNull() ? null : value.asInt();
  }

  private static LocalDate date(JsonNode node, String field) {
    String value = text(node, field);
    return value == null ? null : LocalDate.parse(value);
  }
}
